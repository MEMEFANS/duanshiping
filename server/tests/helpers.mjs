import assert from 'node:assert/strict';
import { once } from 'node:events';
import { mkdtempSync, rmSync } from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { createServer } from '../src/app.mjs';
import { loadConfig } from '../src/config.mjs';

export const ADMIN_PHONE = '13800138000';
export const TEST_SECRET = 'gongmu-test-secret-with-at-least-32-characters-0123456789';

export const DEFAULT_TEST_ENV = Object.freeze({
  NODE_ENV: 'test',
  HOST: '127.0.0.1',
  APP_SECRET: TEST_SECRET,
  OTP_TTL_SECONDS: '300',
  OTP_RESEND_SECONDS: '0',
  OTP_PHONE_DAILY_LIMIT: '100',
  OTP_IP_DAILY_LIMIT: '1000',
  OTP_RATE_WINDOW_SECONDS: '86400',
  SESSION_TTL_DAYS: '30',
  ADMIN_PHONE,
  ADMIN_NAME: '测试管理员',
  SMS_PROVIDER: 'mock',
  PAYMENT_PROVIDER: 'sandbox',
  PUSH_PROVIDER: 'log',
  MODERATION_PROVIDER: 'local',
  ALLOWED_ORIGIN: 'http://allowed.example',
  PUBLIC_BASE_URL: 'http://127.0.0.1:3000',
});

/**
 * Each test gets its own temp-file SQLite DB and ephemeral 127.0.0.1 port.
 * The server owns the DB, so `close()` also closes SQLite and removes temp files.
 */
export async function startTestServer(overrides = {}, options = {}) {
  const tempDir = mkdtempSync(path.join(os.tmpdir(), 'gongmu-server-test-'));
  const databasePath = path.join(tempDir, 'test.sqlite');
  const env = { ...DEFAULT_TEST_ENV, DATABASE_PATH: databasePath, ...overrides };
  const config = loadConfig(env, { loadDotEnv: false });
  const server = createServer({ config, fetchImpl: options.fetchImpl });
  server.listen(0, '127.0.0.1');
  await once(server, 'listening');
  const baseUrl = `http://127.0.0.1:${server.address().port}`;

  async function request(method, endpoint, opts = {}) {
    const headers = { ...(opts.headers || {}) };
    if (opts.token) headers.authorization = `Bearer ${opts.token}`;
    let body;
    if (opts.rawBody !== undefined) {
      body = opts.rawBody;
    } else if (opts.body !== undefined) {
      headers['content-type'] = 'application/json';
      body = JSON.stringify(opts.body);
    }
    const response = await fetch(`${baseUrl}${endpoint}`, { method, headers, body });
    const text = await response.text();
    let json = null;
    if (text) {
      try {
        json = JSON.parse(text);
      } catch {
        json = null;
      }
    }
    return { status: response.status, headers: response.headers, json, text };
  }

  let closed = false;
  async function close() {
    if (closed) return;
    closed = true;
    const done = once(server, 'close');
    server.close();
    server.closeIdleConnections();
    await done;
    rmSync(tempDir, { recursive: true, force: true });
  }

  return {
    server,
    services: server.app.services,
    db: server.app.db,
    config,
    baseUrl,
    tempDir,
    request,
    close,
  };
}

export async function login(
  request,
  phone,
  { nickname = '测试幕友', handle, bio, avatarColor, complete = true } = {},
) {
  const sent = await request('POST', '/api/v1/auth/otp/request', { body: { phone } });
  assert.equal(sent.status, 200, `OTP request failed: ${sent.text}`);
  assert.equal(sent.json.ok, true);
  const code = sent.json.data.devCode;
  assert.equal(code, '123456', 'non-production mock must expose the fixed dev code');
  const verified = await request('POST', '/api/v1/auth/otp/verify', {
    body: { phone, code },
    headers: { 'user-agent': 'gongmu-test-client/1.0' },
  });
  assert.equal(verified.status, 200, `OTP verify failed: ${verified.text}`);
  let { token, user, needsProfile } = verified.json.data;
  if (complete && needsProfile) {
    const patch = { nickname };
    if (handle !== undefined) patch.handle = handle;
    if (bio !== undefined) patch.bio = bio;
    if (avatarColor !== undefined) patch.avatarColor = avatarColor;
    const updated = await request('PATCH', '/api/v1/me', { token, body: patch });
    assert.equal(updated.status, 200, `profile completion failed: ${updated.text}`);
    user = updated.json.data.user;
    needsProfile = false;
  }
  return { token, user, needsProfile, sent, verified };
}

export function projectPayload(overrides = {}) {
  const now = Date.now();
  return {
    title: '测试漫剧项目',
    tagline: '点亮一个值得等待的故事',
    synopsis:
      '这是一个用于接口测试的原创漫剧项目，讲述一群普通人在城市灯火中彼此照亮、共同完成一部作品的温暖故事。',
    genre: '都市轻喜',
    genres: ['都市轻喜', '治愈'],
    cover: 'sunset-space',
    goal: 30000,
    endAt: new Date(now + 7 * 24 * 60 * 60 * 1000).toISOString(),
    episodeCount: 8,
    duration: '5–7 分钟 / 集',
    tools: ['即梦 AI'],
    creatorNote: '期待与你一起把故事做成。',
    highlights: [{ label: '原创故事', text: '从第一集开始认真讲故事。' }],
    milestones: [
      {
        id: 'ms_1',
        title: '完成首支先导片',
        description: '发布第一支先导片。',
        targetDate: new Date(now + 14 * 24 * 60 * 60 * 1000).toISOString(),
        done: false,
      },
    ],
    tiers: [
      {
        title: '早鸟同行',
        description: '以早鸟价格支持项目启动。',
        price: 50,
        limit: 2,
        estimatedDelivery: '2027-06',
        perks: ['片尾鸣谢'],
        popular: true,
      },
      {
        title: '限定收藏',
        description: '获得限定数字收藏与更新优先看。',
        price: 100,
        limit: null,
        estimatedDelivery: '2027-08',
        perks: ['片尾鸣谢', '限定数字收藏'],
      },
    ],
    ...overrides,
  };
}

export async function createProject(request, token, overrides = {}) {
  const response = await request('POST', '/api/v1/projects', {
    token,
    body: projectPayload(overrides),
  });
  return response;
}

export async function createAndApprove(request, creatorToken, adminToken, overrides = {}) {
  const created = await createProject(request, creatorToken, overrides);
  assert.equal(created.status, 201, `project creation failed: ${created.text}`);
  assert.equal(created.json.data.project.reviewStatus, 'pending');
  let project = created.json.data.project;
  const reviewed = await request('POST', `/api/v1/admin/projects/${project.id}/review`, {
    token: adminToken,
    body: { approve: true, note: '测试审核通过' },
  });
  assert.equal(reviewed.status, 200, `project approval failed: ${reviewed.text}`);
  project = reviewed.json.data.project;
  return project;
}

export async function loginAdmin(request) {
  return login(request, ADMIN_PHONE);
}
