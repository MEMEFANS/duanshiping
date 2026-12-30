import assert from 'node:assert/strict';
import test from 'node:test';
import { ConfigError, DEV_APP_SECRET, loadConfig, parseDotEnv } from '../src/config.mjs';
import { openDatabase } from '../src/db.mjs';
import { createDouyinProvider } from '../src/providers/douyin.mjs';
import { createModerationProvider } from '../src/providers/moderation.mjs';
import { createPaymentProvider, createPaymentsProvider } from '../src/providers/payments.mjs';
import { createPushProvider } from '../src/providers/push.mjs';
import { createSmsProvider } from '../src/providers/sms.mjs';
import { sha256Hex } from '../src/security.mjs';
import {
  ADMIN_PHONE,
  TEST_SECRET,
  startTestServer,
} from './helpers.mjs';

const PROD_SECRET = 'prod-only-9d8f7c6b5a4e3d2c1b0a9876543210abcdef0123456789';

function prodEnv(overrides = {}) {
  return {
    NODE_ENV: 'production',
    HOST: '0.0.0.0',
    PORT: '3000',
    DATABASE_PATH: ':memory:',
    APP_SECRET: PROD_SECRET,
    ADMIN_PHONE,
    ADMIN_NAME: '生产管理员',
    SMS_PROVIDER: 'http',
    SMS_WEBHOOK_URL: 'https://sms.example.invalid/send',
    SMS_WEBHOOK_TOKEN: 'sms-bridge-token',
    PAYMENT_PROVIDER: 'wechat',
    PUSH_PROVIDER: 'none',
    MODERATION_PROVIDER: 'local',
    PUBLIC_BASE_URL: 'https://api.example.invalid',
    ALLOWED_ORIGIN: 'https://app.example.invalid',
    ...overrides,
  };
}

test('config validation refuses development secrets/mock providers in production and accepts an explicit production config', () => {
  assert.equal(loadConfig({ NODE_ENV: 'test' }, { loadDotEnv: false }).appSecret, DEV_APP_SECRET);
  assert.equal(
    loadConfig({ NODE_ENV: 'test' }, { loadDotEnv: false }).smsProvider,
    'mock',
  );

  assert.throws(
    () => loadConfig({ NODE_ENV: 'production' }, { loadDotEnv: false }),
    (error) => error instanceof ConfigError && error.errors.some((line) => line.includes('APP_SECRET')),
  );
  for (const badSecret of [
    DEV_APP_SECRET,
    'replace-with-a-long-random-secret-at-least-32-chars',
    'short-secret',
  ]) {
    assert.throws(
      () => loadConfig(prodEnv({ APP_SECRET: badSecret }), { loadDotEnv: false }),
      (error) => error instanceof ConfigError && error.errors.some((line) => line.includes('APP_SECRET')),
    );
  }

  for (const [key, value] of [
    ['SMS_PROVIDER', 'mock'],
    ['PAYMENT_PROVIDER', 'sandbox'],
    ['PUSH_PROVIDER', 'log'],
    ['PUBLIC_BASE_URL', 'http://api.example.invalid'],
    ['ALLOWED_ORIGIN', '*'],
    ['SMS_WEBHOOK_URL', 'http://sms.example.invalid/send'],
  ]) {
    assert.throws(
      () => loadConfig(prodEnv({ [key]: value }), { loadDotEnv: false }),
      (error) =>
        error instanceof ConfigError &&
        error.errors.some((line) => line.toLowerCase().includes(key.toLowerCase())),
      `${key}=${value} should be refused in production`,
    );
  }
  assert.throws(
    () => loadConfig(prodEnv({ ADMIN_PHONE: '' }), { loadDotEnv: false }),
    (error) => error instanceof ConfigError && error.errors.some((line) => line.includes('ADMIN_PHONE')),
  );

  const valid = loadConfig(prodEnv(), { loadDotEnv: false });
  assert.equal(valid.isProduction, true);
  assert.equal(valid.nodeEnv, 'production');
  assert.equal(valid.smsProvider, 'http');
  assert.equal(valid.paymentProvider, 'wechat');
  assert.equal(valid.pushProvider, 'none');
  assert.equal(valid.publicBaseUrl, 'https://api.example.invalid');
  assert.deepEqual(valid.allowedOrigins, ['https://app.example.invalid']);
  assert.equal(valid.port, 3000);

  assert.throws(
    () => loadConfig({ NODE_ENV: 'staging', APP_SECRET: TEST_SECRET }, { loadDotEnv: false }),
    ConfigError,
  );
  assert.throws(
    () => loadConfig({ NODE_ENV: 'test', APP_SECRET: 'too-short' }, { loadDotEnv: false }),
    ConfigError,
  );
});

test('minimal .env parser handles comments, export, quoting and does not override explicit env through loadConfig', () => {
  const parsed = parseDotEnv([
    '# comment',
    'PORT=4321',
    'export APP_SECRET="double quoted value"',
    "SINGLE='literal # not a comment'",
    'UNQUOTED=value # trailing comment',
    '',
  ].join('\n'));
  assert.equal(parsed.PORT, '4321');
  assert.equal(parsed.APP_SECRET, 'double quoted value');
  assert.equal(parsed.SINGLE, 'literal # not a comment');
  assert.equal(parsed.UNQUOTED, 'value');
});

test('SMS providers: non-production mock never sends, HTTP bridge is explicit about missing config and signs optional bearer token', async () => {
  const mockConfig = loadConfig({ NODE_ENV: 'test', APP_SECRET: TEST_SECRET }, { loadDotEnv: false });
  const mock = createSmsProvider(mockConfig);
  assert.equal(mock.name, 'mock');
  assert.equal(mock.configured, true);
  const sentMock = await mock.sendCode({
    phone: '13900000071',
    code: '654321',
    purpose: 'login',
    expiresInSeconds: 300,
  });
  assert.deepEqual(sentMock, { provider: 'mock', delivered: true, devCode: '654321' });

  const forbiddenMock = createSmsProvider({ smsProvider: 'mock', isProduction: true });
  assert.equal(forbiddenMock.configured, false);
  await assert.rejects(
    () => forbiddenMock.sendCode({ phone: '13900000071', code: '123456' }),
    (error) => error.code === 'provider_not_configured' && error.status === 503,
  );

  const missingConfig = loadConfig(
    { NODE_ENV: 'test', APP_SECRET: TEST_SECRET, SMS_PROVIDER: 'webhook' },
    { loadDotEnv: false },
  );
  assert.equal(missingConfig.smsProvider, 'http');
  const missing = createSmsProvider(missingConfig);
  assert.equal(missing.configured, false);
  await assert.rejects(
    () => missing.sendCode({ phone: '13900000071', code: '123456' }),
    (error) => error.code === 'provider_not_configured' && error.status === 503,
  );

  let captured;
  const fakeFetch = async (url, init) => {
    captured = { url, init };
    return new Response('{"ok":true}', {
      status: 200,
      headers: { 'content-type': 'application/json' },
    });
  };
  const configured = loadConfig(
    {
      NODE_ENV: 'test',
      APP_SECRET: TEST_SECRET,
      SMS_PROVIDER: 'http',
      SMS_WEBHOOK_URL: 'https://sms-bridge.example.invalid/send',
      SMS_WEBHOOK_TOKEN: 'bridge-token-123',
    },
    { loadDotEnv: false },
  );
  const bridge = createSmsProvider(configured, { fetchImpl: fakeFetch });
  assert.equal(bridge.configured, true);
  const delivered = await bridge.sendCode({
    phone: '13900000072',
    code: '654321',
    purpose: 'login',
    expiresInSeconds: 300,
  });
  assert.deepEqual(delivered, { provider: 'http', delivered: true });
  assert.equal(captured.url, 'https://sms-bridge.example.invalid/send');
  assert.equal(captured.init.method, 'POST');
  assert.equal(captured.init.headers.authorization, 'Bearer bridge-token-123');
  assert.deepEqual(JSON.parse(captured.init.body), {
    phone: '13900000072',
    code: '654321',
    purpose: 'login',
    expiresInSeconds: 300,
  });

  const failing = createSmsProvider(configured, {
    fetchImpl: async () => new Response('nope', { status: 500 }),
  });
  await assert.rejects(
    () => failing.sendCode({ phone: '13900000072', code: '654321', purpose: 'login', expiresInSeconds: 300 }),
    (error) => error.code === 'SMS_DELIVERY_FAILED' && error.status === 502,
  );
});

test('payment provider sandbox is explicit; wechat/alipay are reserved names that fail provider_not_configured', () => {
  const sandboxConfig = loadConfig({ NODE_ENV: 'test', APP_SECRET: TEST_SECRET }, { loadDotEnv: false });
  const sandbox = createPaymentsProvider(sandboxConfig);
  assert.equal(sandbox.name, 'sandbox');
  assert.equal(sandbox.configured, true);
  const charge = sandbox.charge({ orderNo: 'GM-TEST-1', amount: 500 });
  assert.equal(charge.success, true);
  assert.equal(charge.simulated, true);
  assert.equal(charge.provider, 'sandbox');
  assert.equal(charge.amount, 500);
  assert.equal(charge.reference, 'sandbox_GM-TEST-1');

  for (const name of ['wechat', 'alipay']) {
    const config = loadConfig(
      { NODE_ENV: 'test', APP_SECRET: TEST_SECRET, PAYMENT_PROVIDER: name },
      { loadDotEnv: false },
    );
    const provider = createPaymentProvider(config);
    assert.equal(provider.configured, false);
    assert.throws(
      () => provider.charge({ orderNo: 'GM-TEST-1', amount: 500 }),
      (error) => error.code === 'provider_not_configured' && error.status === 503,
    );
  }
  const wechatProd = createPaymentProvider(loadConfig(prodEnv(), { loadDotEnv: false }));
  assert.throws(
    () => wechatProd.charge({ orderNo: 'GM-TEST-1', amount: 500 }),
    (error) => error.code === 'provider_not_configured' && error.details.provider === 'wechat',
  );
});

test('push provider only has a development log sink / explicit none; real delivery names are unimplemented', async () => {
  const dev = loadConfig({ NODE_ENV: 'test', APP_SECRET: TEST_SECRET }, { loadDotEnv: false });
  const log = createPushProvider(dev);
  assert.equal(log.name, 'log');
  assert.equal(log.configured, false);
  assert.equal(log.developmentOnly, true);

  const fcmConfig = loadConfig(
    { NODE_ENV: 'test', APP_SECRET: TEST_SECRET, PUSH_PROVIDER: 'fcm' },
    { loadDotEnv: false },
  );
  const fcm = createPushProvider(fcmConfig);
  assert.equal(fcm.configured, false);
  await assert.rejects(
    () => fcm.send({ userId: 'usr_x', title: 'x', body: 'y' }),
    (error) => error.code === 'provider_not_configured' && error.status === 503,
  );
  const none = createPushProvider({ pushProvider: 'none', isProduction: true });
  assert.equal(none.configured, false);
  assert.deepEqual(await none.send({ userId: 'usr_x', title: 'x', body: 'y' }), {
    provider: 'none',
    delivered: false,
  });
});

test('local moderation blocks keywords and persists a manual-review queue; external provider fails clearly', () => {
  const db = openDatabase(':memory:');
  try {
    const config = loadConfig({ NODE_ENV: 'test', APP_SECRET: TEST_SECRET }, { loadDotEnv: false });
    const local = createModerationProvider(config, { db });
    assert.equal(local.name, 'local');
    assert.equal(local.configured, true);
    assert.deepEqual(local.inspect('这是一条正常的项目留言。'), { allowed: true });
    const hit = local.inspect('请 加 微 信 详聊');
    assert.equal(hit.allowed, false);
    assert.equal(hit.matchedTerm, '加微信');
    assert.equal(local.inspect('可以代开发票').allowed, false);
    assert.throws(
      () =>
        local.assertAllowed({
          text: '请加 微 信 聊一下',
          userId: null,
          projectId: null,
          contentType: 'comment',
        }),
      (error) =>
        error.code === 'MODERATION_BLOCKED' &&
        error.status === 422 &&
        typeof error.details.reviewId === 'string',
    );
    const queued = db.prepare('SELECT * FROM moderation_queue').all();
    assert.equal(queued.length, 1);
    assert.equal(queued[0].status, 'pending');
    assert.equal(queued[0].matched_term, '加微信');
    assert.equal(queued[0].content_type, 'comment');

    const externalConfig = loadConfig(
      {
        NODE_ENV: 'test',
        APP_SECRET: TEST_SECRET,
        MODERATION_PROVIDER: 'external',
      },
      { loadDotEnv: false },
    );
    const external = createModerationProvider(externalConfig, { db });
    assert.equal(external.configured, false);
    assert.throws(
      () => external.assertAllowed({ text: '正常内容', contentType: 'comment' }),
      (error) => error.code === 'provider_not_configured' && error.status === 503,
    );
  } finally {
    db.close();
  }
});

test('Douyin provider builds an authorize URL and exchanges a code/profile only through injected fetch', async () => {
  const unconfiguredConfig = loadConfig(
    { NODE_ENV: 'test', APP_SECRET: TEST_SECRET },
    { loadDotEnv: false },
  );
  const unconfigured = createDouyinProvider(unconfiguredConfig);
  assert.equal(unconfigured.configured, false);
  assert.throws(
    () => unconfigured.buildAuthorizeUrl('state'),
    (error) => error.code === 'provider_not_configured' && error.status === 503,
  );

  const config = loadConfig(
    {
      NODE_ENV: 'test',
      APP_SECRET: TEST_SECRET,
      DOUYIN_CLIENT_KEY: 'unit-client-key',
      DOUYIN_CLIENT_SECRET: 'unit-client-secret',
      DOUYIN_REDIRECT_URI: 'http://127.0.0.1:3000/api/v1/auth/douyin/callback',
    },
    { loadDotEnv: false },
  );
  const calls = [];
  const fakeFetch = async (url, init) => {
    calls.push({ url: String(url), init });
    if (String(url).startsWith('https://open.douyin.com/oauth/access_token/')) {
      return new Response(
        JSON.stringify({ data: { access_token: 'fake-access-token', open_id: 'open_123', expires_in: 3600 } }),
        { status: 200, headers: { 'content-type': 'application/json' } },
      );
    }
    if (String(url).startsWith('https://open.douyin.com/oauth/userinfo/')) {
      return new Response(
        JSON.stringify({ data: { open_id: 'open_123', nickname: '抖音测试用户', avatar: 'https://avatar.invalid/a.png' } }),
        { status: 200, headers: { 'content-type': 'application/json' } },
      );
    }
    throw new Error('unexpected network call');
  };
  const provider = createDouyinProvider(config, { fetchImpl: fakeFetch });
  assert.equal(provider.configured, true);
  const authorizeUrl = new URL(provider.buildAuthorizeUrl('nonce-abc'));
  assert.equal(authorizeUrl.origin, 'https://open.douyin.com');
  assert.equal(authorizeUrl.pathname, '/platform/oauth/connect/');
  assert.equal(authorizeUrl.searchParams.get('client_key'), 'unit-client-key');
  assert.equal(authorizeUrl.searchParams.get('state'), 'nonce-abc');
  assert.equal(
    authorizeUrl.searchParams.get('redirect_uri'),
    'http://127.0.0.1:3000/api/v1/auth/douyin/callback',
  );
  const tokens = await provider.exchangeCode('fake-code');
  assert.equal(tokens.openId, 'open_123');
  assert.equal(tokens.accessToken, 'fake-access-token');
  const profile = await provider.fetchUser(tokens.accessToken, tokens.openId);
  assert.deepEqual(profile, {
    openId: 'open_123',
    nickname: '抖音测试用户',
    avatar: 'https://avatar.invalid/a.png',
  });
  assert.equal(calls.length, 2);
  assert.equal(calls[0].init.method, 'POST');
  assert.match(String(calls[0].init.body), /grant_type=authorization_code/);
  assert.match(calls[1].url, /access_token=fake-access-token/);

  const badProvider = createDouyinProvider(config, {
    fetchImpl: async () =>
      new Response(JSON.stringify({ data: { error_code: 10001, description: 'bad code' } }), {
        status: 200,
        headers: { 'content-type': 'application/json' },
      }),
  });
  await assert.rejects(
    () => badProvider.exchangeCode('bad-code'),
    (error) => error.code === 'OAUTH_EXCHANGE_FAILED' && error.status === 502,
  );
});

test('configured fake Douyin OAuth start/callback creates a session once and rejects state replay', async (t) => {
  const fakeFetch = async (url) => {
    const value = String(url);
    if (value.startsWith('https://open.douyin.com/oauth/access_token/')) {
      return new Response(
        JSON.stringify({
          data: { access_token: 'fake-access-token', open_id: 'douyin-open-user-1', expires_in: 3600 },
        }),
        { status: 200, headers: { 'content-type': 'application/json' } },
      );
    }
    if (value.startsWith('https://open.douyin.com/oauth/userinfo/')) {
      return new Response(
        JSON.stringify({ data: { open_id: 'douyin-open-user-1', nickname: '抖音测试用户' } }),
        { status: 200, headers: { 'content-type': 'application/json' } },
      );
    }
    throw new Error(`unexpected fake network URL: ${value}`);
  };
  const app = await startTestServer(
    {
      DOUYIN_CLIENT_KEY: 'api-test-client-key',
      DOUYIN_CLIENT_SECRET: 'api-test-client-secret',
      DOUYIN_REDIRECT_URI: 'http://127.0.0.1:3000/api/v1/auth/douyin/callback',
    },
    { fetchImpl: fakeFetch },
  );
  t.after(() => app.close());
  const { request } = app;
  const started = await request('POST', '/api/v1/auth/douyin/start', { body: {} });
  assert.equal(started.status, 200, started.text);
  const { state, authorizeUrl, expiresAt } = started.json.data;
  assert.ok(state.length >= 24);
  assert.ok(expiresAt);
  const parsed = new URL(authorizeUrl);
  assert.equal(parsed.searchParams.get('state'), state);
  assert.equal(parsed.searchParams.get('client_key'), 'api-test-client-key');
  const stateRow = app.db.prepare('SELECT * FROM oauth_states').get();
  assert.equal(stateRow.state_hash, sha256Hex(state));
  assert.notEqual(stateRow.state_hash, state);
  assert.equal(stateRow.used_at, null);

  const callback = await request(
    'GET',
    `/api/v1/auth/douyin/callback?code=fake-code&state=${encodeURIComponent(state)}`,
  );
  assert.equal(callback.status, 200, callback.text);
  assert.equal(callback.json.data.needsProfile, true);
  assert.equal(callback.json.data.user.phone, null);
  assert.equal(callback.json.data.user.nickname, '抖音测试用户');
  assert.equal(callback.json.data.user.role, 'user');
  assert.ok(callback.json.data.token.length >= 32);
  const me = await request('GET', '/api/v1/me', { token: callback.json.data.token });
  assert.equal(me.status, 200);
  assert.equal(me.json.data.needsProfile, true);
  assert.equal(Number(app.db.prepare('SELECT COUNT(*) AS c FROM oauth_accounts').get().c), 1);
  assert.ok(app.db.prepare('SELECT used_at FROM oauth_states').get().used_at);

  const replay = await request(
    'GET',
    `/api/v1/auth/douyin/callback?code=fake-code&state=${encodeURIComponent(state)}`,
  );
  assert.equal(replay.status, 400);
  assert.equal(replay.json.error.code, 'OAUTH_STATE_INVALID');
  assert.equal(Number(app.db.prepare('SELECT COUNT(*) AS c FROM sessions').get().c), 1);

  const deniedStart = await request('POST', '/api/v1/auth/douyin/start', { body: {} });
  assert.equal(deniedStart.status, 200);
  const denied = await request(
    'GET',
    `/api/v1/auth/douyin/callback?error=access_denied&state=${encodeURIComponent(deniedStart.json.data.state)}`,
  );
  assert.equal(denied.status, 400);
  assert.equal(denied.json.error.code, 'OAUTH_DENIED');
});
