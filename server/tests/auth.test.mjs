import assert from 'node:assert/strict';
import test from 'node:test';
import {
  ADMIN_PHONE,
  createProject,
  login,
  startTestServer,
} from './helpers.mjs';

test('health endpoints, request IDs, security headers and exact-origin CORS', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const { request } = app;

  for (const endpoint of ['/healthz', '/api/v1/health']) {
    const res = await request('GET', endpoint, {
      headers: { origin: 'http://allowed.example', 'x-request-id': 'client-req-12345' },
    });
    assert.equal(res.status, 200);
    assert.equal(res.json.ok, true);
    assert.equal(res.json.data.database, 'ok');
    assert.equal(res.headers.get('x-request-id'), 'client-req-12345');
    assert.equal(res.headers.get('access-control-allow-origin'), 'http://allowed.example');
    assert.equal(res.headers.get('x-content-type-options'), 'nosniff');
    assert.equal(res.headers.get('x-frame-options'), 'DENY');
    assert.equal(res.headers.get('cache-control'), 'no-store');
    assert.match(res.headers.get('content-security-policy'), /default-src 'none'/);
  }

  const blockedOrigin = await request('GET', '/healthz', {
    headers: { origin: 'http://evil.example' },
  });
  assert.equal(blockedOrigin.status, 200);
  assert.equal(blockedOrigin.headers.get('access-control-allow-origin'), null);
  assert.equal(blockedOrigin.headers.get('access-control-allow-credentials'), null);

  const preflight = await request('OPTIONS', '/api/v1/projects', {
    headers: {
      origin: 'http://allowed.example',
      'access-control-request-method': 'POST',
      'access-control-request-headers': 'authorization,content-type',
    },
  });
  assert.equal(preflight.status, 204);
  assert.equal(preflight.headers.get('access-control-allow-origin'), 'http://allowed.example');
  assert.match(preflight.headers.get('access-control-allow-headers'), /Authorization/);
  assert.match(preflight.headers.get('access-control-allow-methods'), /PATCH/);

  const badPreflight = await request('OPTIONS', '/api/v1/projects', {
    headers: { origin: 'http://evil.example' },
  });
  assert.equal(badPreflight.status, 204);
  assert.equal(badPreflight.headers.get('access-control-allow-origin'), null);

  const generatedId = await request('GET', '/does-not-exist');
  assert.equal(generatedId.status, 404);
  assert.equal(generatedId.json.ok, false);
  assert.equal(generatedId.json.error.code, 'ROUTE_NOT_FOUND');
  assert.equal(generatedId.json.error.requestId, generatedId.headers.get('x-request-id'));
  assert.equal('stack' in generatedId.json.error, false);

  const wrongMethod = await request('POST', '/healthz');
  assert.equal(wrongMethod.status, 405);
  assert.equal(wrongMethod.json.error.code, 'METHOD_NOT_ALLOWED');
  assert.match(wrongMethod.headers.get('allow'), /GET/);

  const unsafeHeader = await request('GET', '/healthz', {
    headers: { 'x-request-id': 'bad id with spaces and <script>' },
  });
  assert.notEqual(unsafeHeader.headers.get('x-request-id'), 'bad id with spaces and <script>');
  assert.ok(unsafeHeader.headers.get('x-request-id'));
});

test('OTP login, profile completion gate, profile validation, duplicate handle and logout', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const { request } = app;
  const phone = '13900000001';

  const badPhone = await request('POST', '/api/v1/auth/otp/request', { body: { phone: '12800138000' } });
  assert.equal(badPhone.status, 400);
  assert.equal(badPhone.json.error.code, 'VALIDATION_ERROR');

  const sent = await request('POST', '/api/v1/auth/otp/request', { body: { phone } });
  assert.equal(sent.status, 200);
  assert.equal(sent.json.data.provider, 'mock');
  assert.equal(sent.json.data.devCode, '123456');
  assert.equal(sent.text.includes('code_hash'), false);

  const wrong = await request('POST', '/api/v1/auth/otp/verify', {
    body: { phone, code: '000000' },
  });
  assert.equal(wrong.status, 400);
  assert.equal(wrong.json.error.code, 'OTP_INVALID');
  assert.equal(wrong.json.error.details.attemptsRemaining, 4);

  const verified = await request('POST', '/api/v1/auth/otp/verify', {
    body: { phone, code: '123456' },
    headers: { 'user-agent': 'gongmu-test-client/1.0' },
  });
  assert.equal(verified.status, 200);
  assert.equal(verified.json.data.needsProfile, true);
  assert.equal(verified.json.data.user.role, 'user');
  assert.equal(verified.json.data.user.profileCompleted, false);
  assert.equal(verified.json.data.user.phone, phone);
  const token = verified.json.data.token;
  assert.ok(token.length >= 32);

  const me = await request('GET', '/api/v1/me', { token });
  assert.equal(me.status, 200);
  assert.equal(me.json.data.needsProfile, true);

  const blockedCreate = await createProject(request, token);
  assert.equal(blockedCreate.status, 403);
  assert.equal(blockedCreate.json.error.code, 'PROFILE_INCOMPLETE');

  const roleAttempt = await request('PATCH', '/api/v1/me', {
    token,
    body: { role: 'admin' },
  });
  assert.equal(roleAttempt.status, 400);
  assert.equal(roleAttempt.json.error.code, 'FIELD_NOT_ALLOWED');
  assert.ok(roleAttempt.json.error.details.fields.includes('role'));
  const stillUser = await request('GET', '/api/v1/me', { token });
  assert.equal(stillUser.json.data.user.role, 'user');

  const bioOnly = await request('PATCH', '/api/v1/me', { token, body: { bio: '还没有设置昵称' } });
  assert.equal(bioOnly.status, 400);
  assert.equal(bioOnly.json.error.code, 'PROFILE_REQUIRED');

  const shortName = await request('PATCH', '/api/v1/me', { token, body: { nickname: 'A' } });
  assert.equal(shortName.status, 400);
  assert.equal(shortName.json.error.code, 'VALIDATION_ERROR');

  const badColor = await request('PATCH', '/api/v1/me', {
    token,
    body: { nickname: '夜航幕友', avatarColor: '#000000' },
  });
  assert.equal(badColor.status, 400);
  assert.equal(badColor.json.error.details.field, 'avatarColor');

  const longBio = await request('PATCH', '/api/v1/me', {
    token,
    body: { nickname: '夜航幕友', bio: 'x'.repeat(121) },
  });
  assert.equal(longBio.status, 400);
  assert.equal(longBio.json.error.details.field, 'bio');

  const completed = await request('PATCH', '/api/v1/me', {
    token,
    body: {
      nickname: '夜航幕友',
      handle: 'night_friend',
      bio: '把一个小故事认真做好。',
      avatarColor: '#2E9B8F',
    },
  });
  assert.equal(completed.status, 200);
  assert.equal(completed.json.data.needsProfile, false);
  assert.equal(completed.json.data.user.handle, '@night_friend');
  assert.equal(completed.json.data.user.bio, '把一个小故事认真做好。');
  assert.equal(completed.json.data.user.avatarColor, '#2E9B8F');

  const second = await login(request, '13900000002', { complete: false });
  const duplicateHandle = await request('PATCH', '/api/v1/me', {
    token: second.token,
    body: { nickname: '第二位幕友', handle: 'NIGHT_FRIEND' },
  });
  assert.equal(duplicateHandle.status, 409);
  assert.equal(duplicateHandle.json.error.code, 'HANDLE_TAKEN');
  const completedSecond = await request('PATCH', '/api/v1/me', {
    token: second.token,
    body: { nickname: '第二位幕友' },
  });
  assert.equal(completedSecond.status, 200);
  assert.equal(completedSecond.json.data.user.handle, null);

  const noAuth = await request('GET', '/api/v1/me');
  assert.equal(noAuth.status, 401);
  assert.equal(noAuth.json.error.code, 'UNAUTHENTICATED');
  const badAuth = await request('GET', '/api/v1/me', { headers: { authorization: 'Bearer nope' } });
  assert.equal(badAuth.status, 401);

  const logout = await request('POST', '/api/v1/auth/logout', { token });
  assert.equal(logout.status, 200);
  assert.equal(logout.json.data.revoked, true);
  const afterLogout = await request('GET', '/api/v1/me', { token });
  assert.equal(afterLogout.status, 401);
  assert.equal(afterLogout.json.error.code, 'UNAUTHENTICATED');

  // The raw OTP must never be persisted; only its HMAC is stored.
  const otpRows = app.db
    .prepare("SELECT code_hash FROM otp_codes WHERE phone = ? AND purpose = 'login'")
    .all(phone);
  assert.ok(otpRows.length >= 1);
  assert.ok(otpRows.every((row) => /^[a-f0-9]{64}$/.test(row.code_hash) && row.code_hash !== '123456'));
});

test('OTP attempt cap, expiry and fresh-code invalidation', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const { request } = app;
  const phone = '13900000003';
  let sent = await request('POST', '/api/v1/auth/otp/request', { body: { phone } });
  assert.equal(sent.status, 200);

  for (let i = 0; i < 4; i += 1) {
    const wrong = await request('POST', '/api/v1/auth/otp/verify', {
      body: { phone, code: '000000' },
    });
    assert.equal(wrong.status, 400);
    assert.equal(wrong.json.error.code, 'OTP_INVALID');
    assert.equal(wrong.json.error.details.attemptsRemaining, 4 - i);
  }
  const fifth = await request('POST', '/api/v1/auth/otp/verify', {
    body: { phone, code: '000000' },
  });
  assert.equal(fifth.status, 429);
  assert.equal(fifth.json.error.code, 'OTP_TOO_MANY_ATTEMPTS');
  const correctAfterCap = await request('POST', '/api/v1/auth/otp/verify', {
    body: { phone, code: '123456' },
  });
  assert.equal(correctAfterCap.status, 429);

  // A new request replaces the exhausted code.
  sent = await request('POST', '/api/v1/auth/otp/request', { body: { phone } });
  assert.equal(sent.status, 200);
  const fresh = await request('POST', '/api/v1/auth/otp/verify', {
    body: { phone, code: '123456' },
  });
  assert.equal(fresh.status, 200);

  const expiryPhone = '13900000004';
  await request('POST', '/api/v1/auth/otp/request', { body: { phone: expiryPhone } });
  app.db
    .prepare(
      "UPDATE otp_codes SET expires_at = ? WHERE phone = ? AND purpose = 'login' AND consumed_at IS NULL",
    )
    .run(new Date(Date.now() - 1000).toISOString(), expiryPhone);
  const expired = await request('POST', '/api/v1/auth/otp/verify', {
    body: { phone: expiryPhone, code: '123456' },
  });
  assert.equal(expired.status, 400);
  assert.equal(expired.json.error.code, 'OTP_EXPIRED');
});

test('OTP resend interval is enforced with retryAfterSeconds', async (t) => {
  const app = await startTestServer({ OTP_RESEND_SECONDS: '60' });
  t.after(() => app.close());
  const { request } = app;
  const phone = '13900000005';
  const first = await request('POST', '/api/v1/auth/otp/request', { body: { phone } });
  assert.equal(first.status, 200);
  const second = await request('POST', '/api/v1/auth/otp/request', { body: { phone } });
  assert.equal(second.status, 429);
  assert.equal(second.json.error.code, 'OTP_RESEND_TOO_SOON');
  assert.ok(second.json.error.details.retryAfterSeconds >= 1);
  assert.ok(second.json.error.details.retryAfterSeconds <= 60);
  const verify = await request('POST', '/api/v1/auth/otp/verify', {
    body: { phone, code: '123456' },
  });
  assert.equal(verify.status, 200);
});

test('OTP per-phone and per-IP persisted limits', async (t) => {
  const phoneLimited = await startTestServer({ OTP_PHONE_DAILY_LIMIT: '2', OTP_IP_DAILY_LIMIT: '100' });
  t.after(() => phoneLimited.close());
  for (let i = 0; i < 2; i += 1) {
    const res = await phoneLimited.request('POST', '/api/v1/auth/otp/request', {
      body: { phone: '13900000006' },
    });
    assert.equal(res.status, 200);
  }
  const blockedPhone = await phoneLimited.request('POST', '/api/v1/auth/otp/request', {
    body: { phone: '13900000006' },
  });
  assert.equal(blockedPhone.status, 429);
  assert.equal(blockedPhone.json.error.code, 'OTP_RATE_LIMITED');
  assert.equal(blockedPhone.json.error.details.scope, 'phone');
  const otherPhone = await phoneLimited.request('POST', '/api/v1/auth/otp/request', {
    body: { phone: '13900000007' },
  });
  assert.equal(otherPhone.status, 200);

  const ipLimited = await startTestServer({ OTP_PHONE_DAILY_LIMIT: '100', OTP_IP_DAILY_LIMIT: '2' });
  t.after(() => ipLimited.close());
  for (const phone of ['13900000008', '13900000009']) {
    const res = await ipLimited.request('POST', '/api/v1/auth/otp/request', { body: { phone } });
    assert.equal(res.status, 200);
  }
  const blockedIp = await ipLimited.request('POST', '/api/v1/auth/otp/request', {
    body: { phone: '13900000010' },
  });
  assert.equal(blockedIp.status, 429);
  assert.equal(blockedIp.json.error.code, 'OTP_RATE_LIMITED');
  assert.equal(blockedIp.json.error.details.scope, 'ip');
});

test('ADMIN_PHONE bootstrap creates an admin only after OTP verification; normal users are forbidden', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const { request } = app;
  const normal = await login(request, '13900000011');
  const forbidden = await request('GET', '/api/v1/admin/overview', { token: normal.token });
  assert.equal(forbidden.status, 403);
  assert.equal(forbidden.json.error.code, 'FORBIDDEN');
  assert.equal(normal.user.role, 'user');

  const adminSent = await request('POST', '/api/v1/auth/otp/request', {
    body: { phone: ADMIN_PHONE },
  });
  assert.equal(adminSent.status, 200);
  const admin = await request('POST', '/api/v1/auth/otp/verify', {
    body: { phone: ADMIN_PHONE, code: '123456' },
  });
  assert.equal(admin.status, 200);
  assert.equal(admin.json.data.user.role, 'admin');
  assert.equal(admin.json.data.user.nickname, '测试管理员');
  assert.equal(admin.json.data.needsProfile, false);
  assert.equal(admin.json.data.user.phone, ADMIN_PHONE);
  const overview = await request('GET', '/api/v1/admin/overview', { token: admin.json.data.token });
  assert.equal(overview.status, 200);
  assert.equal(overview.json.data.users.admins, 1);
  assert.ok(overview.json.data.users.total >= 2);
});

test('session listing never leaks hashes/tokens; revoke another session; logout and expiry deny access', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const { request } = app;
  const phone = '13900000012';
  const first = await login(request, phone, { nickname: '会话一号' });
  const second = await login(request, phone, { nickname: '会话二号' });
  const third = await login(request, phone, { nickname: '会话三号' });

  const listed = await request('GET', '/api/v1/me/sessions', { token: first.token });
  assert.equal(listed.status, 200);
  assert.equal(listed.json.data.items.length, 3);
  assert.equal(listed.text.includes(first.token), false);
  assert.equal(listed.text.includes(second.token), false);
  assert.equal(listed.text.includes('tokenHash'), false);
  assert.equal(listed.text.includes('token_hash'), false);
  const current = listed.json.data.items.filter((item) => item.current);
  assert.equal(current.length, 1);
  assert.equal(current[0].id, first.verified.json.data.sessionId);
  assert.ok(current[0].device.includes('gongmu-test-client'));
  assert.ok(listed.json.data.items.every((item) => !('tokenHash' in item) && !('token_hash' in item)));

  const other = listed.json.data.items.find((item) => !item.current);
  const revoked = await request('DELETE', `/api/v1/me/sessions/${other.id}`, { token: first.token });
  assert.equal(revoked.status, 200);
  assert.equal(revoked.json.data.revoked, true);
  // Exactly one of the two other tokens was revoked; the remaining one still works.
  const checks = await Promise.all([
    request('GET', '/api/v1/me', { token: second.token }),
    request('GET', '/api/v1/me', { token: third.token }),
  ]);
  assert.deepEqual(checks.map((r) => r.status).sort(), [200, 401]);

  const outsider = await login(request, '13900000014', { nickname: '无关幕友' });
  const notMine = await request('DELETE', `/api/v1/me/sessions/${current[0].id}`, {
    token: outsider.token,
  });
  assert.equal(notMine.status, 404);
  assert.equal(notMine.json.error.code, 'SESSION_NOT_FOUND');
  assert.equal((await request('GET', '/api/v1/me', { token: first.token })).status, 200);

  const logout = await request('POST', '/api/v1/auth/logout', { token: first.token });
  assert.equal(logout.status, 200);
  assert.equal((await request('GET', '/api/v1/me', { token: first.token })).status, 401);

  const fourth = await login(request, phone, { nickname: '会话四号' });
  app.db
    .prepare('UPDATE sessions SET expires_at = ? WHERE user_id = ? AND revoked_at IS NULL')
    .run(new Date(Date.now() - 1000).toISOString(), fourth.user.id);
  const expired = await request('GET', '/api/v1/me', { token: fourth.token });
  assert.equal(expired.status, 401);
  assert.equal(expired.json.error.code, 'UNAUTHENTICATED');
});

test('JSON body size limit, malformed JSON and unsupported media type are safe envelope errors', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const { request } = app;

  const huge = await request('POST', '/api/v1/auth/otp/request', {
    rawBody: JSON.stringify({ phone: '13900000013', padding: 'x'.repeat(1024 * 1024) }),
    headers: { 'content-type': 'application/json' },
  });
  assert.equal(huge.status, 413);
  assert.equal(huge.json.ok, false);
  assert.equal(huge.json.error.code, 'PAYLOAD_TOO_LARGE');

  const malformed = await request('POST', '/api/v1/auth/otp/request', {
    rawBody: '{"phone":',
    headers: { 'content-type': 'application/json' },
  });
  assert.equal(malformed.status, 400);
  assert.equal(malformed.json.error.code, 'INVALID_JSON');

  const arrayBody = await request('POST', '/api/v1/auth/otp/request', {
    rawBody: '["13900000013"]',
    headers: { 'content-type': 'application/json' },
  });
  assert.equal(arrayBody.status, 400);
  assert.equal(arrayBody.json.error.code, 'INVALID_JSON');

  const wrongType = await request('POST', '/api/v1/auth/otp/request', {
    rawBody: 'phone=13900000013',
    headers: { 'content-type': 'application/x-www-form-urlencoded' },
  });
  assert.equal(wrongType.status, 415);
  assert.equal(wrongType.json.error.code, 'UNSUPPORTED_MEDIA_TYPE');
});

test('unconfigured Douyin endpoints return 503 provider_not_configured', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const start = await app.request('POST', '/api/v1/auth/douyin/start', { body: {} });
  assert.equal(start.status, 503);
  assert.equal(start.json.error.code, 'provider_not_configured');
  const callback = await app.request('GET', '/api/v1/auth/douyin/callback');
  assert.equal(callback.status, 503);
  assert.equal(callback.json.error.code, 'provider_not_configured');
  assert.equal(Number(app.db.prepare('SELECT COUNT(*) AS count FROM oauth_states').get().count), 0);
});
