import http from 'node:http';
import { randomUUID } from 'node:crypto';
import { AppError } from './errors.mjs';
import { resolveClientIp } from './client-ip.mjs';
import { openDatabase } from './db.mjs';
import { Router, readJsonBody, sendEmpty, sendJson } from './http.mjs';
import { nowIso } from './security.mjs';
import { createSmsProvider } from './providers/sms.mjs';
import { createPaymentProvider } from './providers/payments.mjs';
import { createDouyinProvider } from './providers/douyin.mjs';
import { createPushProvider } from './providers/push.mjs';
import { createModerationProvider } from './providers/moderation.mjs';
import { AccountService } from './services/accounts.mjs';
import { AccountLifecycleService } from './services/account-lifecycle.mjs';
import { AdminService } from './services/admin.mjs';
import { AuditService } from './services/audit.mjs';
import { AuthService } from './services/auth.mjs';
import { NotificationService } from './services/notifications.mjs';
import { ProjectService } from './services/projects.mjs';
import { SocialService } from './services/social.mjs';
import { registerAdminRoutes } from './routes/admin.mjs';
import { registerAdminConsoleRoutes } from './routes/admin-console.mjs';
import { registerAuthRoutes } from './routes/auth.mjs';
import { registerMeRoutes } from './routes/me.mjs';
import { registerProjectRoutes } from './routes/projects.mjs';
import { registerPublicRoutes } from './routes/public.mjs';

const REQUEST_ID_RE = /^[A-Za-z0-9_.-]{8,64}$/;

function applySecurityHeaders(res, requestId, config) {
  res.setHeader('X-Request-Id', requestId);
  res.setHeader('X-Content-Type-Options', 'nosniff');
  res.setHeader('X-Frame-Options', 'DENY');
  res.setHeader('Referrer-Policy', 'no-referrer');
  res.setHeader('Content-Security-Policy', "default-src 'none'; frame-ancestors 'none'");
  res.setHeader('Permissions-Policy', 'camera=(), microphone=(), geolocation=()');
  res.setHeader('Cache-Control', 'no-store');
  if (config.isProduction) {
    res.setHeader('Strict-Transport-Security', 'max-age=31536000; includeSubDomains');
  }
}

function applyCors(req, res, config) {
  const origin = req.headers.origin;
  if (typeof origin === 'string' && config.allowedOrigins.includes(origin)) {
    res.setHeader('Access-Control-Allow-Origin', origin);
    res.setHeader('Vary', 'Origin');
    res.setHeader('Access-Control-Allow-Headers', 'Authorization, Content-Type, X-Request-Id');
    res.setHeader('Access-Control-Allow-Methods', 'GET, POST, PUT, PATCH, DELETE, OPTIONS');
    res.setHeader('Access-Control-Max-Age', '600');
  }
}

function errorEnvelope(error, requestId) {
  if (error instanceof AppError) {
    return {
      status: error.status,
      payload: {
        ok: false,
        error: {
          code: error.code,
          message: error.message,
          ...(error.details !== undefined ? { details: error.details } : {}),
          requestId,
        },
      },
    };
  }
  const message = String(error && error.message ? error.message : error);
  if (/constraint failed/i.test(message)) {
    return {
      status: 409,
      payload: {
        ok: false,
        error: {
          code: 'DATA_CONFLICT',
          message: '请求与已有数据冲突或不符合数据约束',
          requestId,
        },
      },
    };
  }
  return {
    status: 500,
    payload: {
      ok: false,
      error: { code: 'INTERNAL_ERROR', message: '服务器内部错误，请稍后重试', requestId },
    },
  };
}

export function buildApp({ config, db, fetchImpl = globalThis.fetch }) {
  if (!config) throw new Error('buildApp requires a validated config');
  if (!db) throw new Error('buildApp requires an open database');

  const sms = createSmsProvider(config, { fetchImpl });
  const payments = createPaymentProvider(config);
  const douyin = createDouyinProvider(config, { fetchImpl });
  const push = createPushProvider(config);
  const moderation = createModerationProvider(config, { db });

  const notifications = new NotificationService({ db });
  const audit = new AuditService({ db });
  const auth = new AuthService({ db, config, sms, douyin });
  const accounts = new AccountService({ db });
  const accountLifecycle = new AccountLifecycleService({ db, auth, audit });
  const projects = new ProjectService({
    db,
    config,
    payments,
    moderation,
    notifications,
    audit,
  });
  const social = new SocialService({ db });
  const admin = new AdminService({ db, projects, notifications, audit, moderation });

  const services = {
    auth,
    accounts,
    accountLifecycle,
    projects,
    social,
    admin,
    notifications,
    audit,
    providers: { sms, payments, douyin, push, moderation },
    version: '1.0.0',
    nowIso,
  };

  const router = new Router();
  registerAdminConsoleRoutes(router);
  registerPublicRoutes(router);
  registerAuthRoutes(router);
  registerMeRoutes(router);
  registerProjectRoutes(router);
  registerAdminRoutes(router);

  async function handler(req, res) {
    const inboundId = req.headers['x-request-id'];
    const requestId =
      typeof inboundId === 'string' && REQUEST_ID_RE.test(inboundId) ? inboundId : randomUUID();
    applySecurityHeaders(res, requestId, config);
    applyCors(req, res, config);

    let allowedMethods = [];
    try {
      if (req.method === 'OPTIONS') {
        sendEmpty(res, 204);
        return;
      }
      let url;
      try {
        url = new URL(req.url || '/', 'http://localhost');
      } catch {
        throw new AppError('INVALID_URL', 400, '请求 URL 不正确');
      }
      const match = router.match(req.method, url.pathname);
      allowedMethods = match.allowed;
      if (!match.handler) {
        if (match.allowed.length) {
          throw new AppError('METHOD_NOT_ALLOWED', 405, '该接口不支持此 HTTP 方法', {
            allowed: match.allowed,
          });
        }
        throw new AppError('ROUTE_NOT_FOUND', 404, '接口不存在');
      }

      let body;
      if (req.method !== 'GET' && req.method !== 'HEAD') {
        body = await readJsonBody(req);
      }
      const ctx = {
        req,
        res,
        requestId,
        params: match.params,
        query: url.searchParams,
        body,
        ip: resolveClientIp(
          req.socket.remoteAddress,
          req.headers['x-forwarded-for'],
          config.trustedProxyHops,
        ),
        device: String(req.headers['user-agent'] || ''),
        db,
        config,
        services,
      };
      const out = await match.handler(ctx);
      if (!res.writableEnded) {
        sendJson(res, out && out.status ? out.status : 200, {
          ok: true,
          data: out ? out.data ?? null : null,
        });
      }
    } catch (error) {
      const mapped = errorEnvelope(error, requestId);
      if (!(error instanceof AppError) && mapped.status >= 500) {
        // Never log request bodies, OTPs or secrets; stack and route are enough
        // to correlate a server-side failure with the client request ID.
        const safePath = String(req.url || '').split('?')[0].slice(0, 300);
        console.error(`[gongmu:error] requestId=${requestId} method=${req.method} path=${safePath}`);
        console.error(error);
      }
      if (res.writableEnded) return;
      if (res.headersSent) {
        res.destroy();
        return;
      }
      const headers = {};
      if (mapped.status === 405 && allowedMethods.length) {
        headers.Allow = allowedMethods.join(', ');
      }
      sendJson(res, mapped.status, mapped.payload, headers);
    }
  }

  return { handler, router, services, config, db };
}

/** Create the Node HTTP server without listening. The caller owns listen/close. */
export function createServer(options = {}) {
  const { config, db: providedDb, fetchImpl } = options;
  if (!config) throw new Error('createServer requires a validated config');
  const db = providedDb || openDatabase(config.databasePath);
  const app = buildApp({ config, db, fetchImpl });
  const server = http.createServer((req, res) => {
    Promise.resolve(app.handler(req, res)).catch((error) => {
      console.error('[gongmu:fatal] uncaught request handler rejection');
      console.error(error);
      if (!res.headersSent) {
        sendJson(res, 500, {
          ok: false,
          error: { code: 'INTERNAL_ERROR', message: '服务器内部错误，请稍后重试' },
        });
      } else {
        res.destroy();
      }
    });
  });
  server.app = app;
  server.db = db;
  server.config = config;
  if (!providedDb) {
    server.on('close', () => {
      try {
        db.close();
      } catch {
        // Closing an already-closed DB during shutdown is harmless.
      }
    });
  }
  return server;
}
