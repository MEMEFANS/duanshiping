import assert from 'node:assert/strict';
import test from 'node:test';
import {
  ADMIN_PHONE,
  TEST_SECRET,
  createProject,
  login,
  loginAdmin,
  startTestServer,
} from './helpers.mjs';

test('admin console static shell and assets are same-origin, CSP compatible and free of inline script/style or secrets', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const { request } = app;

  const page = await request('GET', '/admin');
  assert.equal(page.status, 200);
  assert.match(page.headers.get('content-type'), /^text\/html/);
  assert.equal(page.headers.get('x-content-type-options'), 'nosniff');
  assert.equal(page.headers.get('x-frame-options'), 'DENY');
  assert.equal(page.headers.get('cache-control'), 'no-store');
  assert.equal(page.headers.get('cross-origin-resource-policy'), 'same-origin');
  const csp = page.headers.get('content-security-policy');
  assert.ok(csp);
  for (const directive of [
    "default-src 'self'",
    "script-src 'self'",
    "style-src 'self'",
    "connect-src 'self'",
    "img-src 'self' data:",
    "frame-ancestors 'none'",
    "object-src 'none'",
    "base-uri 'none'",
  ]) {
    assert.ok(csp.includes(directive), `CSP missing ${directive}`);
  }
  assert.equal(csp.includes('unsafe-inline'), false);
  assert.equal(csp.includes('unsafe-eval'), false);
  assert.equal(page.text.includes('本地管理后台'), true);
  assert.equal(page.text.includes('运维控制台'), true);
  assert.match(page.text, /<script\s+src="\/admin\/admin\.js"\s+defer><\/script>/);
  assert.match(page.text, /<link\s+rel="stylesheet"\s+href="\/admin\/admin\.css">/);
  assert.doesNotMatch(page.text, /<script(?![^>]*\bsrc=)/i);
  assert.doesNotMatch(page.text, /<style\b/i);
  assert.doesNotMatch(page.text, /\son[a-z]+\s*=/i);
  assert.doesNotMatch(page.text, /\sstyle\s*=/i);
  assert.equal(/(?:src|href)=["']https?:\/\//i.test(page.text), false);

  const slashPage = await request('GET', '/admin/');
  assert.equal(slashPage.status, 200);
  assert.equal(slashPage.text, page.text);

  const css = await request('GET', '/admin/admin.css');
  assert.equal(css.status, 200);
  assert.match(css.headers.get('content-type'), /^text\/css/);
  assert.equal(css.headers.get('content-security-policy'), csp);
  assert.match(css.text, /@media\s*\(max-width:\s*900px\)/);
  assert.equal(css.text.includes('@import'), false);
  assert.equal(css.text.includes('url('), false);
  assert.equal(/(?:https?:)?\/\//i.test(css.text), false);

  const js = await request('GET', '/admin/admin.js');
  assert.equal(js.status, 200);
  assert.match(js.headers.get('content-type'), /^text\/javascript/);
  assert.equal(js.headers.get('content-security-policy'), csp);
  assert.equal(js.text.includes('sessionStorage'), true);
  assert.equal(js.text.includes('localStorage'), false);
  assert.equal(js.text.includes('/api/v1/auth/otp/request'), true);
  assert.equal(js.text.includes('/api/v1/auth/otp/verify'), true);
  assert.equal(js.text.includes('/api/v1/auth/logout'), true);
  assert.equal(js.text.includes('/api/v1/me'), true);
  assert.equal(js.text.includes('innerHTML'), false);
  assert.equal(js.text.includes('outerHTML'), false);
  assert.equal(js.text.includes('insertAdjacentHTML'), false);
  assert.equal(js.text.includes('document.write'), false);
  assert.equal(js.text.includes('.style'), false);
  assert.equal(js.text.includes('eval('), false);
  assert.equal(js.text.includes('new Function'), false);
  assert.equal(/https?:\/\//i.test(js.text), false);
  assert.equal(/localStorage|sessionStorage\.setItem\([^)]*localStorage/.test(js.text), false);
  for (const assetText of [page.text, css.text, js.text]) {
    assert.equal(assetText.includes(TEST_SECRET), false);
    assert.equal(assetText.includes(ADMIN_PHONE), false);
    assert.equal(assetText.includes('token_hash'), false);
  }

  const favicon = await request('GET', '/admin/favicon.svg');
  assert.equal(favicon.status, 200);
  assert.match(favicon.headers.get('content-type'), /^image\/svg\+xml/);

  const indexHtml = await request('GET', '/admin/index.html');
  assert.equal(indexHtml.status, 200);
  assert.equal(indexHtml.text, page.text);

  const missing = await request('GET', '/admin/no-such-asset.js');
  assert.equal(missing.status, 404);
  assert.equal(missing.json.ok, false);
  assert.equal(missing.json.error.code, 'ROUTE_NOT_FOUND');

  const health = await request('GET', '/healthz');
  assert.equal(health.headers.get('content-security-policy'), "default-src 'none'; frame-ancestors 'none'");
});

test('admin bootstrap status is public-but-minimal and reports unset ADMIN_PHONE without leaking a phone', async (t) => {
  const configured = await startTestServer();
  t.after(() => configured.close());
  const yes = await configured.request('GET', '/api/v1/auth/admin-status');
  assert.equal(yes.status, 200);
  assert.deepEqual(yes.json.data, { adminConfigured: true });
  assert.equal(yes.text.includes(ADMIN_PHONE), false);

  const unconfigured = await startTestServer({ ADMIN_PHONE: '' });
  t.after(() => unconfigured.close());
  const no = await unconfigured.request('GET', '/api/v1/auth/admin-status');
  assert.equal(no.status, 200);
  assert.deepEqual(no.json.data, { adminConfigured: false });
  const normal = await login(unconfigured.request, '13900000101', { nickname: '未配置时普通用户' });
  assert.equal(normal.user.role, 'user');
  assert.equal(normal.needsProfile, false);
});

test('admin users API is RBAC protected, suspends ordinary users safely, protects admins and records audit', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const { request } = app;
  const admin = await loginAdmin(request);
  const normal = await login(request, '13900000102', { nickname: '待停用幕友' });
  const other = await login(request, '13900000103', { nickname: '待保护管理员' });

  const normalList = await request('GET', '/api/v1/admin/users', { token: normal.token });
  assert.equal(normalList.status, 403);
  assert.equal(normalList.json.error.code, 'FORBIDDEN');
  const normalStatus = await request('POST', `/api/v1/admin/users/${admin.user.id}/status`, {
    token: normal.token,
    body: { status: 'disabled' },
  });
  assert.equal(normalStatus.status, 403);
  assert.equal(normalStatus.json.error.code, 'FORBIDDEN');

  const listed = await request('GET', '/api/v1/admin/users?limit=100', { token: admin.token });
  assert.equal(listed.status, 200, listed.text);
  assert.equal(listed.json.data.pagination.total, 3);
  assert.equal(listed.text.includes('tokenHash'), false);
  assert.equal(listed.text.includes('token_hash'), false);
  const adminRow = listed.json.data.items.find((user) => user.id === admin.user.id);
  const normalRow = listed.json.data.items.find((user) => user.id === normal.user.id);
  assert.equal(adminRow.role, 'admin');
  assert.equal(adminRow.status, 'active');
  assert.equal(adminRow.activeSessionCount, 1);
  assert.equal(normalRow.role, 'user');
  assert.equal(normalRow.status, 'active');
  assert.equal(normalRow.phone, '13900000102');
  assert.equal(normalRow.profileCompleted, true);
  assert.equal(normalRow.activeSessionCount, 1);
  assert.equal('passwordHash' in normalRow, false);

  const selfSuspend = await request('POST', `/api/v1/admin/users/${admin.user.id}/status`, {
    token: admin.token,
    body: { status: 'disabled' },
  });
  assert.equal(selfSuspend.status, 409);
  assert.equal(selfSuspend.json.error.code, 'CANNOT_CHANGE_SELF_STATUS');

  const invalidStatus = await request('POST', `/api/v1/admin/users/${normal.user.id}/status`, {
    token: admin.token,
    body: { status: 'deleted' },
  });
  assert.equal(invalidStatus.status, 400);
  assert.equal(invalidStatus.json.error.code, 'VALIDATION_ERROR');
  const unknownField = await request('POST', `/api/v1/admin/users/${normal.user.id}/status`, {
    token: admin.token,
    body: { status: 'disabled', role: 'admin' },
  });
  assert.equal(unknownField.status, 400);
  assert.equal(unknownField.json.error.code, 'FIELD_NOT_ALLOWED');
  const unknownUser = await request('POST', '/api/v1/admin/users/usr_missing/status', {
    token: admin.token,
    body: { status: 'disabled' },
  });
  assert.equal(unknownUser.status, 404);
  assert.equal(unknownUser.json.error.code, 'USER_NOT_FOUND');

  const suspended = await request('POST', `/api/v1/admin/users/${normal.user.id}/status`, {
    token: admin.token,
    body: { status: 'disabled' },
  });
  assert.equal(suspended.status, 200, suspended.text);
  assert.equal(suspended.json.data.changed, true);
  assert.equal(suspended.json.data.user.status, 'disabled');
  assert.equal(suspended.json.data.user.role, 'user');
  assert.equal(suspended.json.data.user.activeSessionCount, 0);
  const revoked = await request('GET', '/api/v1/me', { token: normal.token });
  assert.equal(revoked.status, 401);
  assert.equal(revoked.json.error.code, 'UNAUTHENTICATED');
  // A disabled user cannot establish a new session through OTP either.
  const otpRequest = await request('POST', '/api/v1/auth/otp/request', {
    body: { phone: '13900000102' },
  });
  assert.equal(otpRequest.status, 200);
  const blockedLogin = await request('POST', '/api/v1/auth/otp/verify', {
    body: { phone: '13900000102', code: '123456' },
  });
  assert.equal(blockedLogin.status, 403);
  assert.equal(blockedLogin.json.error.code, 'ACCOUNT_DISABLED');

  const disabledList = await request('GET', '/api/v1/admin/users?status=disabled&q=13900000102', {
    token: admin.token,
  });
  assert.equal(disabledList.status, 200);
  assert.equal(disabledList.json.data.pagination.total, 1);
  assert.equal(disabledList.json.data.items[0].id, normal.user.id);
  const searched = await request('GET', `/api/v1/admin/users?q=${encodeURIComponent('待停用')}&role=user`, {
    token: admin.token,
  });
  assert.equal(searched.status, 200);
  assert.equal(searched.json.data.items.some((user) => user.id === normal.user.id), true);
  const invalidFilter = await request('GET', '/api/v1/admin/users?role=superuser', { token: admin.token });
  assert.equal(invalidFilter.status, 400);
  assert.equal(invalidFilter.json.error.code, 'VALIDATION_ERROR');

  const unchanged = await request('POST', `/api/v1/admin/users/${normal.user.id}/status`, {
    token: admin.token,
    body: { status: 'disabled' },
  });
  assert.equal(unchanged.status, 200);
  assert.equal(unchanged.json.data.changed, false);
  assert.equal(unchanged.json.data.user.status, 'disabled');

  const enabled = await request('POST', `/api/v1/admin/users/${normal.user.id}/status`, {
    token: admin.token,
    body: { status: 'active' },
  });
  assert.equal(enabled.status, 200, enabled.text);
  assert.equal(enabled.json.data.changed, true);
  assert.equal(enabled.json.data.user.status, 'active');
  assert.equal((await request('GET', '/api/v1/me', { token: normal.token })).status, 401);
  const relogin = await login(request, '13900000102', { nickname: '重新启用幕友' });
  assert.equal(relogin.user.status, 'active');
  assert.equal((await request('GET', '/api/v1/me', { token: relogin.token })).status, 200);

  // Another admin account is deliberately protected from this narrow endpoint.
  app.db.prepare("UPDATE users SET role = 'admin' WHERE id = ?").run(other.user.id);
  const otherAdminProtected = await request('POST', `/api/v1/admin/users/${other.user.id}/status`, {
    token: admin.token,
    body: { status: 'disabled' },
  });
  assert.equal(otherAdminProtected.status, 409);
  assert.equal(otherAdminProtected.json.error.code, 'ADMIN_ACCOUNT_PROTECTED');
  assert.equal((await request('GET', '/api/v1/me', { token: other.token })).status, 200);

  const audit = await request('GET', '/api/v1/admin/audit-logs?limit=100', { token: admin.token });
  assert.equal(audit.status, 200);
  const statusLogs = audit.json.data.items.filter((item) => item.action === 'user.status.update');
  assert.ok(statusLogs.length >= 2);
  assert.ok(statusLogs.some((item) => item.entityId === normal.user.id && item.detail.after === 'disabled' && item.detail.revokedSessions >= 1));
  assert.ok(statusLogs.some((item) => item.entityId === normal.user.id && item.detail.after === 'active'));
  assert.ok(statusLogs.every((item) => item.actorId === admin.user.id));
});

test('console API smoke flow: OTP admin login -> overview -> pending project -> approve -> public detail -> audit', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const { request } = app;
  const creator = await login(request, '13900000104', { nickname: '控制台冒烟创作者' });

  const otp = await request('POST', '/api/v1/auth/otp/request', {
    body: { phone: ADMIN_PHONE },
    headers: { 'user-agent': 'gongmu-admin-console-test/1.0' },
  });
  assert.equal(otp.status, 200);
  assert.equal(otp.json.data.devCode, '123456');
  const verified = await request('POST', '/api/v1/auth/otp/verify', {
    body: { phone: ADMIN_PHONE, code: otp.json.data.devCode },
    headers: { 'user-agent': 'gongmu-admin-console-test/1.0' },
  });
  assert.equal(verified.status, 200, verified.text);
  assert.equal(verified.json.data.user.role, 'admin');
  const token = verified.json.data.token;

  const me = await request('GET', '/api/v1/me', { token });
  assert.equal(me.status, 200);
  assert.equal(me.json.data.user.role, 'admin');

  const created = await createProject(request, creator.token, {
    title: '控制台审核冒烟',
    slug: 'console-review-smoke',
  });
  assert.equal(created.status, 201, created.text);
  const project = created.json.data.project;
  assert.equal(project.reviewStatus, 'pending');

  const overview = await request('GET', '/api/v1/admin/overview', { token });
  assert.equal(overview.status, 200);
  assert.ok(overview.json.data.projects.pending >= 1);
  assert.ok(overview.json.data.users.admins >= 1);
  const pendingList = await request('GET', '/api/v1/admin/projects?reviewStatus=pending&limit=50', {
    token,
  });
  assert.equal(pendingList.status, 200, pendingList.text);
  const listed = pendingList.json.data.items.find((item) => item.id === project.id);
  assert.ok(listed);
  assert.equal(listed.title, '控制台审核冒烟');
  assert.equal(listed.creator.nickname, '控制台冒烟创作者');

  const detailBefore = await request('GET', `/api/v1/projects/${project.slug}`, { token });
  assert.equal(detailBefore.status, 200);
  assert.equal(detailBefore.json.data.project.synopsis.length >= 30, true);
  assert.equal(detailBefore.json.data.project.tiers.length, 2);

  const approved = await request('POST', `/api/v1/admin/projects/${project.id}/review`, {
    token,
    body: { approve: true, note: '管理控制台冒烟通过' },
  });
  assert.equal(approved.status, 200, approved.text);
  assert.equal(approved.json.data.project.reviewStatus, 'approved');
  const publicDetail = await request('GET', `/api/v1/projects/${project.slug}`);
  assert.equal(publicDetail.status, 200);
  assert.equal(publicDetail.json.data.project.title, '控制台审核冒烟');
  assert.ok(publicDetail.json.data.project.publishedAt);

  const audit = await request('GET', '/api/v1/admin/audit-logs?limit=50', { token });
  assert.equal(audit.status, 200);
  const reviewLog = audit.json.data.items.find(
    (item) => item.action === 'project.review' && item.entityId === project.id,
  );
  assert.ok(reviewLog);
  assert.equal(reviewLog.actorId, verified.json.data.user.id);
  assert.equal(reviewLog.actorName, verified.json.data.user.nickname);
  assert.equal(reviewLog.detail.approve, true);
  assert.equal(reviewLog.detail.note, '管理控制台冒烟通过');

  const logout = await request('POST', '/api/v1/auth/logout', { token });
  assert.equal(logout.status, 200);
  assert.equal((await request('GET', '/api/v1/admin/overview', { token })).status, 401);
});
