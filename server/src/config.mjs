import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

export const SERVER_ROOT = path.resolve(fileURLToPath(new URL('..', import.meta.url)));
export const DEV_APP_SECRET = 'gongmu-development-only-secret-change-me';

const MOBILE_RE = /^1[3-9]\d{9}$/;
const PLACEHOLDER_SECRET_RE = /change[-_ ]?me|replace[-_ ]?with|example|placeholder|development[-_ ]?only/i;

export class ConfigError extends Error {
  constructor(errors) {
    super(`Invalid server configuration:\n- ${errors.join('\n- ')}`);
    this.name = 'ConfigError';
    this.errors = errors;
  }
}

/**
 * Minimal .env reader (no dependency). Supports comments, optional `export`,
 * single/double quoted values and the common backslash escapes.
 */
export function parseDotEnv(text) {
  const result = {};
  for (const rawLine of String(text).replace(/^\uFEFF/, '').split(/\r?\n/)) {
    let line = rawLine.trim();
    if (!line || line.startsWith('#')) continue;
    if (line.startsWith('export ')) line = line.slice(7).trim();
    const eq = line.indexOf('=');
    if (eq <= 0) continue;
    const key = line.slice(0, eq).trim();
    if (!/^[A-Za-z_][A-Za-z0-9_]*$/.test(key)) continue;
    let value = line.slice(eq + 1).trim();
    if (value.startsWith('"') && value.endsWith('"') && value.length >= 2) {
      value = value
        .slice(1, -1)
        .replace(/\\n/g, '\n')
        .replace(/\\r/g, '\r')
        .replace(/\\t/g, '\t')
        .replace(/\\"/g, '"')
        .replace(/\\\\/g, '\\');
    } else if (value.startsWith("'") && value.endsWith("'") && value.length >= 2) {
      value = value.slice(1, -1);
    } else {
      const hash = value.search(/\s#/);
      if (hash >= 0) value = value.slice(0, hash).trimEnd();
    }
    result[key] = value;
  }
  return result;
}

function readDotEnv(envPath) {
  try {
    return parseDotEnv(fs.readFileSync(envPath, 'utf8'));
  } catch (error) {
    if (error && error.code === 'ENOENT') return {};
    throw error;
  }
}

function isValidOrigin(raw) {
  try {
    const u = new URL(raw);
    return (u.protocol === 'http:' || u.protocol === 'https:') && u.origin === raw;
  } catch {
    return false;
  }
}

/**
 * Read and validate configuration. With loadDotEnv=true, explicit environment
 * values win over server/.env. Errors intentionally never include values of
 * secret-looking keys.
 */
export function loadConfig(env = process.env, options = {}) {
  const { loadDotEnv = true, envPath = path.join(SERVER_ROOT, '.env') } = options;
  const merged = { ...env };
  if (loadDotEnv) {
    const fileEnv = readDotEnv(envPath);
    for (const [key, value] of Object.entries(fileEnv)) {
      if (merged[key] === undefined) merged[key] = value;
    }
  }

  const errors = [];
  const get = (key, fallback = '') => {
    const value = merged[key];
    return value === undefined || value === null ? fallback : String(value).trim();
  };
  const integer = (key, fallback, min, max) => {
    const raw = get(key);
    if (raw === '') return fallback;
    if (!/^-?\d+$/.test(raw)) {
      errors.push(`${key} must be an integer`);
      return fallback;
    }
    const value = Number(raw);
    if (!Number.isSafeInteger(value) || value < min || value > max) {
      errors.push(`${key} must be between ${min} and ${max}`);
      return fallback;
    }
    return value;
  };

  const nodeEnv = get('NODE_ENV', 'development');
  if (!['development', 'test', 'production'].includes(nodeEnv)) {
    errors.push('NODE_ENV must be development, test or production');
  }
  const isProduction = nodeEnv === 'production';

  const port = integer('PORT', 3000, 1, 65535);
  const host = get('HOST', '127.0.0.1');
  if (!host || /[\s/]/.test(host)) errors.push('HOST must be a hostname or IP address');

  const databaseRaw = get('DATABASE_PATH', path.join('data', 'gongmu.sqlite'));
  const databasePath =
    databaseRaw === ':memory:' ? ':memory:' : path.resolve(SERVER_ROOT, databaseRaw);
  if (databaseRaw !== ':memory:' && databasePath === path.parse(databasePath).root) {
    errors.push('DATABASE_PATH must point to a file');
  }

  const appSecretRaw = get('APP_SECRET');
  let appSecret = appSecretRaw || (isProduction ? '' : DEV_APP_SECRET);
  if (!appSecret) {
    errors.push('APP_SECRET is required when NODE_ENV=production');
  } else if (appSecret.length < (isProduction ? 32 : 16)) {
    errors.push(`APP_SECRET must be at least ${isProduction ? 32 : 16} characters`);
  } else if (
    isProduction &&
    (appSecret === DEV_APP_SECRET || PLACEHOLDER_SECRET_RE.test(appSecret))
  ) {
    errors.push('APP_SECRET uses a development/placeholder value and is refused');
  }

  const sessionTtlDays = integer('SESSION_TTL_DAYS', 30, 1, 365);
  const otpTtlSeconds = integer('OTP_TTL_SECONDS', 300, 30, 3600);
  const otpResendSeconds = integer('OTP_RESEND_SECONDS', 60, isProduction ? 1 : 0, 3600);
  const otpPhoneDailyLimit = integer('OTP_PHONE_DAILY_LIMIT', 10, 1, 1000);
  const otpIpDailyLimit = integer('OTP_IP_DAILY_LIMIT', 30, 1, 10000);
  const otpRateWindowSeconds = integer('OTP_RATE_WINDOW_SECONDS', 86400, 60, 7 * 86400);
  const trustedProxyHops = integer('TRUSTED_PROXY_HOPS', 0, 0, 10);

  const adminPhone = get('ADMIN_PHONE');
  if (adminPhone && !MOBILE_RE.test(adminPhone)) {
    errors.push('ADMIN_PHONE must be a valid Chinese mobile number');
  }
  if (isProduction && !adminPhone) {
    errors.push('ADMIN_PHONE is required when NODE_ENV=production');
  }
  const adminName = get('ADMIN_NAME', '共幕管理员');
  if ([...adminName].length < 2 || [...adminName].length > 16) {
    errors.push('ADMIN_NAME must be between 2 and 16 characters');
  }

  const smsRaw = get('SMS_PROVIDER', 'mock').toLowerCase();
  if (!['mock', 'http', 'webhook'].includes(smsRaw)) {
    errors.push('SMS_PROVIDER must be mock, http or webhook');
  }
  const smsProvider = smsRaw === 'webhook' ? 'http' : smsRaw;
  if (isProduction && smsProvider === 'mock') {
    errors.push('SMS_PROVIDER=mock is refused when NODE_ENV=production');
  }
  const smsWebhookUrl = get('SMS_WEBHOOK_URL');
  if (smsWebhookUrl) {
    try {
      const u = new URL(smsWebhookUrl);
      if (!['http:', 'https:'].includes(u.protocol)) throw new Error('protocol');
      if (isProduction && u.protocol !== 'https:') throw new Error('https');
    } catch {
      errors.push('SMS_WEBHOOK_URL must be a valid http(s) URL (HTTPS in production)');
    }
  }

  const paymentProvider = get('PAYMENT_PROVIDER', 'sandbox').toLowerCase();
  if (!['sandbox', 'wechat', 'alipay'].includes(paymentProvider)) {
    errors.push('PAYMENT_PROVIDER must be sandbox, wechat or alipay');
  }
  if (isProduction && paymentProvider === 'sandbox') {
    errors.push('PAYMENT_PROVIDER=sandbox is refused when NODE_ENV=production');
  }

  const douyinClientKey = get('DOUYIN_CLIENT_KEY');
  const douyinClientSecret = get('DOUYIN_CLIENT_SECRET');
  const douyinRedirectUri = get('DOUYIN_REDIRECT_URI');
  if (douyinRedirectUri) {
    try {
      const u = new URL(douyinRedirectUri);
      if (!['http:', 'https:'].includes(u.protocol)) throw new Error('protocol');
      if (isProduction && u.protocol !== 'https:') throw new Error('https');
    } catch {
      errors.push('DOUYIN_REDIRECT_URI must be a valid http(s) URL (HTTPS in production)');
    }
  }

  const pushProvider = get('PUSH_PROVIDER', isProduction ? 'none' : 'log').toLowerCase();
  if (!['log', 'none', 'fcm', 'apns', 'vendor'].includes(pushProvider)) {
    errors.push('PUSH_PROVIDER must be log, none, fcm, apns or vendor');
  }
  if (isProduction && pushProvider === 'log') {
    errors.push('PUSH_PROVIDER=log is refused when NODE_ENV=production');
  }

  const moderationProvider = get('MODERATION_PROVIDER', 'local').toLowerCase();
  if (!['local', 'external'].includes(moderationProvider)) {
    errors.push('MODERATION_PROVIDER must be local or external');
  }

  const allowedOriginRaw = get('ALLOWED_ORIGIN');
  const allowedOrigins = allowedOriginRaw
    ? allowedOriginRaw.split(',').map((s) => s.trim()).filter(Boolean)
    : [];
  for (const origin of allowedOrigins) {
    if (!isValidOrigin(origin)) {
      errors.push('ALLOWED_ORIGIN must be a comma-separated list of exact http(s) origins without paths');
      break;
    }
  }

  const publicBaseUrlDefault = `http://127.0.0.1:${port}`;
  const publicBaseUrlRaw = get('PUBLIC_BASE_URL', isProduction ? '' : publicBaseUrlDefault);
  if (!publicBaseUrlRaw) {
    errors.push('PUBLIC_BASE_URL is required when NODE_ENV=production');
  } else {
    try {
      const u = new URL(publicBaseUrlRaw);
      if (!['http:', 'https:'].includes(u.protocol) || u.search || u.hash) {
        throw new Error('format');
      }
      if (isProduction && u.protocol !== 'https:') throw new Error('https');
    } catch {
      errors.push('PUBLIC_BASE_URL must be a valid HTTPS base URL in production (no query/hash)');
    }
  }

  if (errors.length) throw new ConfigError(errors);

  return Object.freeze({
    nodeEnv,
    isProduction,
    port,
    host,
    databasePath,
    appSecret,
    sessionTtlDays,
    otpTtlSeconds,
    otpResendSeconds,
    otpPhoneDailyLimit,
    otpIpDailyLimit,
    otpRateWindowSeconds,
    trustedProxyHops,
    adminPhone: adminPhone || null,
    adminName,
    smsProvider,
    smsWebhookUrl,
    smsWebhookToken: get('SMS_WEBHOOK_TOKEN'),
    paymentProvider,
    douyinClientKey,
    douyinClientSecret,
    douyinRedirectUri,
    pushProvider,
    moderationProvider,
    allowedOrigins: Object.freeze(allowedOrigins),
    publicBaseUrl: publicBaseUrlRaw.replace(/\/+$/, ''),
  });
}
