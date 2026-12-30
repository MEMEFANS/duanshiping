import assert from 'node:assert/strict';
import { spawn } from 'node:child_process';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { DatabaseSync } from 'node:sqlite';
import test from 'node:test';
import { fileURLToPath } from 'node:url';
import { backupDatabase } from '../scripts/backup.mjs';
import { restoreDatabase } from '../scripts/restore.mjs';
import { openDatabase } from '../src/db.mjs';
import { sha256Hex } from '../src/security.mjs';
import { seedDemo } from '../src/seed.mjs';
import {
  createAndApprove,
  login,
  loginAdmin,
  startTestServer,
} from './helpers.mjs';

const WORKER_PATH = fileURLToPath(new URL('./otp-race-worker.mjs', import.meta.url));

function tempDir(t, prefix) {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), prefix));
  t.after(() => fs.rmSync(dir, { recursive: true, force: true }));
  return dir;
}

function readAnnouncement(dbPath) {
  const db = new DatabaseSync(dbPath, { readOnly: true });
  try {
    return db.prepare('SELECT announcement FROM ops_config WHERE id = 1').get().announcement;
  } finally {
    db.close();
  }
}

test('creators cannot support their own project, while ordinary backers still can', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const { request } = app;
  const admin = await loginAdmin(request);
  const creator = await login(request, '13900000501', { nickname: '自筹测试作者' });
  const buyer = await login(request, '13900000502', { nickname: '自筹测试买家' });
  const project = await createAndApprove(request, creator.token, admin.token, {
    title: '禁止自筹测试项目',
  });

  const selfTier = await request('POST', `/api/v1/projects/${project.id}/support`, {
    token: creator.token,
    body: { tierId: project.tiers[0].id, idempotencyKey: 'self-tier-attempt-1' },
  });
  assert.equal(selfTier.status, 403, selfTier.text);
  assert.equal(selfTier.json.error.code, 'CANNOT_SUPPORT_OWN_PROJECT');
  const selfCustom = await request('POST', `/api/v1/projects/${project.id}/support`, {
    token: creator.token,
    body: { amount: 500, idempotencyKey: 'self-custom-attempt-1' },
  });
  assert.equal(selfCustom.status, 403, selfCustom.text);
  assert.equal(selfCustom.json.error.code, 'CANNOT_SUPPORT_OWN_PROJECT');

  const afterAttempts = await request('GET', `/api/v1/projects/${project.slug}`);
  assert.equal(afterAttempts.json.data.project.raised, 0);
  assert.equal(afterAttempts.json.data.project.supporters, 0);
  assert.equal(afterAttempts.json.data.project.tiers[0].claimed, 0);
  assert.equal(
    Number(app.db.prepare('SELECT COUNT(*) AS c FROM orders WHERE user_id = ?').get(creator.user.id).c),
    0,
  );

  const buyerSupport = await request('POST', `/api/v1/projects/${project.id}/support`, {
    token: buyer.token,
    body: { tierId: project.tiers[0].id, idempotencyKey: 'ordinary-buyer-key-1' },
  });
  assert.equal(buyerSupport.status, 201, buyerSupport.text);
  const afterBuyer = await request('GET', `/api/v1/projects/${project.slug}`);
  assert.equal(afterBuyer.json.data.project.raised, project.tiers[0].price);
  assert.equal(afterBuyer.json.data.project.supporters, 1);
});

test('idempotency keys are bound to one project, tier and amount; a true replay still returns the original order', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const { request } = app;
  const admin = await loginAdmin(request);
  const creator = await login(request, '13900000511', { nickname: '幂等测试作者' });
  const buyer = await login(request, '13900000512', { nickname: '幂等测试买家' });
  const project = await createAndApprove(request, creator.token, admin.token, {
    title: '幂等绑定项目甲',
  });
  const otherProject = await createAndApprove(request, creator.token, admin.token, {
    title: '幂等绑定项目乙',
  });

  const first = await request('POST', `/api/v1/projects/${project.id}/support`, {
    token: buyer.token,
    body: {
      amount: 25,
      message: '第一笔自定义支持',
      anonymous: true,
      idempotencyKey: 'binding-custom-key-1',
    },
  });
  assert.equal(first.status, 201, first.text);
  const original = first.json.data.order;

  const replay = await request('POST', `/api/v1/projects/${project.id}/support`, {
    token: buyer.token,
    body: {
      amount: 25,
      message: '重放时不改变原订单快照',
      anonymous: false,
      idempotencyKey: 'binding-custom-key-1',
    },
  });
  assert.equal(replay.status, 200, replay.text);
  assert.equal(replay.json.data.duplicate, true);
  assert.equal(replay.json.data.order.id, original.id);
  assert.equal(replay.json.data.order.message, '第一笔自定义支持');
  assert.equal(replay.json.data.order.anonymous, true);
  assert.equal(replay.json.data.order.amount, 25);

  for (const [label, endpoint, body] of [
    ['other project', otherProject.id, { amount: 25, idempotencyKey: 'binding-custom-key-1' }],
    ['other amount', project.id, { amount: 26, idempotencyKey: 'binding-custom-key-1' }],
    [
      'tier instead of custom amount',
      project.id,
      { tierId: project.tiers[0].id, idempotencyKey: 'binding-custom-key-1' },
    ],
  ]) {
    const conflict = await request('POST', `/api/v1/projects/${endpoint}/support`, {
      token: buyer.token,
      body,
    });
    assert.equal(conflict.status, 409, `${label}: ${conflict.text}`);
    assert.equal(conflict.json.error.code, 'IDEMPOTENCY_KEY_REUSED', label);
  }

  const tierOrder = await request('POST', `/api/v1/projects/${project.id}/support`, {
    token: buyer.token,
    body: { tierId: project.tiers[0].id, idempotencyKey: 'binding-tier-key-1' },
  });
  assert.equal(tierOrder.status, 201, tierOrder.text);
  const tierReplay = await request('POST', `/api/v1/projects/${project.id}/support`, {
    token: buyer.token,
    body: { tierId: project.tiers[0].id, idempotencyKey: 'binding-tier-key-1' },
  });
  assert.equal(tierReplay.status, 200, tierReplay.text);
  assert.equal(tierReplay.json.data.duplicate, true);
  assert.equal(tierReplay.json.data.order.id, tierOrder.json.data.order.id);
  const wrongTier = await request('POST', `/api/v1/projects/${project.id}/support`, {
    token: buyer.token,
    body: { tierId: project.tiers[1].id, idempotencyKey: 'binding-tier-key-1' },
  });
  assert.equal(wrongTier.status, 409, wrongTier.text);
  assert.equal(wrongTier.json.error.code, 'IDEMPOTENCY_KEY_REUSED');

  const finalProject = await request('GET', `/api/v1/projects/${project.slug}`);
  const finalOther = await request('GET', `/api/v1/projects/${otherProject.slug}`);
  assert.equal(finalProject.json.data.project.raised, 25 + Number(project.tiers[0].price));
  assert.equal(finalOther.json.data.project.raised, 0);
  assert.equal(finalOther.json.data.project.supporters, 0);
  assert.equal(
    Number(app.db.prepare('SELECT COUNT(*) AS c FROM orders WHERE user_id = ?').get(buyer.user.id).c),
    2,
  );
});

test('deleting an account stops future notifications from replies, broadcasts and admin review events', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const { request } = app;
  const admin = await loginAdmin(request);
  const creator = await login(request, '13900000521', { nickname: '通知清理作者' });
  const user = await login(request, '13900000522', { nickname: '即将注销的留言者' });
  const replier = await login(request, '13900000523', { nickname: '回复者' });
  const project = await createAndApprove(request, creator.token, admin.token, {
    title: '注销后通知测试',
  });
  const userProject = await createAndApprove(request, user.token, admin.token, {
    title: '注销用户遗留项目',
  });
  const comment = await request('POST', `/api/v1/projects/${project.id}/comments`, {
    token: user.token,
    body: { content: '注销之后仍会有人回复这条留言。' },
  });
  assert.equal(comment.status, 201, comment.text);
  const commentId = comment.json.data.comment.id;
  const support = await request('POST', `/api/v1/projects/${project.id}/support`, {
    token: user.token,
    body: { tierId: project.tiers[0].id, idempotencyKey: 'deleted-user-paid-order' },
  });
  assert.equal(support.status, 201, support.text);

  const requested = await request('POST', '/api/v1/me/deletion/request', {
    token: user.token,
    body: {},
  });
  assert.equal(requested.status, 200, requested.text);
  const confirmed = await request('POST', '/api/v1/me/deletion/confirm', {
    token: user.token,
    body: { code: requested.json.data.devCode },
  });
  assert.equal(confirmed.status, 200, confirmed.text);

  const notificationCount = () =>
    Number(
      app.db
        .prepare('SELECT COUNT(*) AS c FROM notifications WHERE user_id = ?')
        .get(user.user.id).c,
    );
  assert.equal(notificationCount(), 0);

  // A reply to the tombstoned user's retained comment used to insert a fresh
  // notification row for the deleted account.
  const reply = await request('POST', `/api/v1/comments/${commentId}/replies`, {
    token: replier.token,
    body: { content: '这是一条发给已注销用户的回复。' },
  });
  assert.equal(reply.status, 201, reply.text);
  assert.equal(notificationCount(), 0);

  // Active users still receive project updates; the deleted buyer reached via
  // its retained paid order must not.
  assert.equal(
    (await request('PUT', `/api/v1/projects/${project.id}/favorite`, { token: replier.token }))
      .status,
    200,
  );
  const update = await request('POST', `/api/v1/projects/${project.id}/updates`, {
    token: creator.token,
    body: { title: '注销后动态', content: '这条动态只应通知仍在使用的账号。' },
  });
  assert.equal(update.status, 201, update.text);
  assert.equal(update.json.data.notified, 1);
  assert.equal(notificationCount(), 0);
  assert.equal(
    Number(
      app.db
        .prepare('SELECT COUNT(*) AS c FROM notifications WHERE user_id = ?')
        .get(replier.user.id).c,
    ),
    1,
  );

  // Admin review notifications for a deleted creator's retained project also
  // must not create new rows for the tombstone.
  const unpublish = await request('POST', `/api/v1/admin/projects/${userProject.id}/unpublish`, {
    token: admin.token,
    body: { note: '测试已注销创作者的审核通知' },
  });
  assert.equal(unpublish.status, 200, unpublish.text);
  assert.equal(notificationCount(), 0);
});

test('douyin start prunes expired OAuth state rows so the unauthenticated table cannot grow forever', async (t) => {
  const app = await startTestServer({
    DOUYIN_CLIENT_KEY: 'test-douyin-client-key',
    DOUYIN_CLIENT_SECRET: 'test-douyin-client-secret',
    DOUYIN_REDIRECT_URI: 'https://app.example.invalid/auth/douyin/callback',
  });
  t.after(() => app.close());
  const { request } = app;
  const start = () => request('POST', '/api/v1/auth/douyin/start', { body: {} });

  const first = await start();
  assert.equal(first.status, 200, first.text);
  const second = await start();
  assert.equal(second.status, 200, second.text);
  const rows = () => app.db.prepare('SELECT state_hash, expires_at FROM oauth_states').all();
  assert.equal(rows().length, 2);

  const firstHash = sha256Hex(first.json.data.state);
  app.db.prepare('UPDATE oauth_states SET expires_at = ? WHERE state_hash = ?').run(
    new Date(Date.now() - 1000).toISOString(),
    firstHash,
  );
  const third = await start();
  assert.equal(third.status, 200, third.text);
  const remaining = rows().map((row) => row.state_hash);
  assert.equal(remaining.includes(firstHash), false);
  assert.equal(remaining.includes(sha256Hex(second.json.data.state)), true);
  assert.equal(remaining.includes(sha256Hex(third.json.data.state)), true);
  assert.equal(remaining.length, 2);
});

test('backup and restore refuse hard-link, symlink and case aliases of the same database file', async (t) => {
  const dir = tempDir(t, 'gongmu-security-alias-');
  const source = path.join(dir, 'live.sqlite');
  const seeded = openDatabase(source);
  try {
    seedDemo(seeded);
    seeded.prepare('UPDATE ops_config SET announcement = ? WHERE id = 1').run('ALIAS-SOURCE-MARKER');
  } finally {
    seeded.close();
  }
  const sourceBytes = fs.readFileSync(source);

  // Hard link: a different path, same inode. Before the guard, passing the
  // alias as the "source" and the real path as destination with --force removed
  // the live pathname while the running server could still be writing to the
  // now-unlinked inode; a restart then silently lost those later writes.
  const hardLink = path.join(dir, 'live-hardlink.sqlite');
  fs.linkSync(source, hardLink);
  await assert.rejects(
    () => backupDatabase({ source: hardLink, destination: source, force: true }),
    /must be different files/,
  );
  assert.deepEqual(fs.readFileSync(source), sourceBytes);
  assert.deepEqual(fs.readFileSync(hardLink), sourceBytes);

  let symlinkCreated = false;
  const symlinkAlias = path.join(dir, 'live-symlink.sqlite');
  try {
    fs.symlinkSync(source, symlinkAlias, 'file');
    symlinkCreated = true;
  } catch (error) {
    if (!['EPERM', 'EACCES', 'ENOTSUP', 'EINVAL'].includes(error.code)) throw error;
  }
  if (symlinkCreated) {
    await assert.rejects(
      () => backupDatabase({ source: symlinkAlias, destination: source, force: true }),
      /must be different files/,
    );
    assert.deepEqual(fs.readFileSync(source), sourceBytes);
    assert.equal(fs.lstatSync(symlinkAlias).isSymbolicLink(), true);
  } else {
    t.diagnostic('symlink creation is not available on this host; hard-link coverage still applies');
  }

  if (process.platform === 'win32' || process.platform === 'darwin') {
    const caseAlias = path.join(dir, path.basename(source).toUpperCase());
    if (fs.existsSync(caseAlias)) {
      await assert.rejects(
        () => backupDatabase({ source: caseAlias, destination: source, force: true }),
        /must be different files/,
      );
      assert.deepEqual(fs.readFileSync(source), sourceBytes);
    }
  }

  const snapshot = path.join(dir, 'snapshot.sqlite');
  await backupDatabase({ source, destination: snapshot });
  const snapshotBytes = fs.readFileSync(snapshot);
  const snapshotLink = path.join(dir, 'snapshot-hardlink.sqlite');
  fs.linkSync(snapshot, snapshotLink);
  assert.throws(
    () =>
      restoreDatabase({
        backupFile: snapshotLink,
        target: snapshot,
        replace: true,
        confirmReplace: true,
      }),
    /must be different files/,
  );
  assert.deepEqual(fs.readFileSync(snapshot), snapshotBytes);
  assert.deepEqual(fs.readFileSync(snapshotLink), snapshotBytes);
});

test('restore rejects a symlink to a live WAL database instead of copying only its main file', (t) => {
  const dir = tempDir(t, 'gongmu-security-wal-link-');
  const live = path.join(dir, 'live.sqlite');
  const alias = path.join(dir, 'backup-alias.sqlite');
  const target = path.join(dir, 'restored.sqlite');
  const db = openDatabase(live);
  let closed = false;
  const closeDb = () => {
    if (closed) return;
    closed = true;
    try {
      db.close();
    } catch {
      // Already closed while skipping a symlink-less platform.
    }
  };
  t.after(closeDb);
  seedDemo(db);
  db.prepare('UPDATE ops_config SET announcement = ? WHERE id = 1').run('WAL-ONLY-MARKER-ALIAS');
  assert.ok(fs.statSync(`${live}-wal`).size > 0, 'expected hot WAL frames');
  let linked = false;
  try {
    fs.symlinkSync(live, alias, 'file');
    linked = true;
  } catch (error) {
    if (!['EPERM', 'EACCES', 'ENOTSUP', 'EINVAL'].includes(error.code)) throw error;
  }
  if (!linked) {
    closeDb();
    t.skip('symlink creation is not available on this host');
    return;
  }
  assert.throws(
    () => restoreDatabase({ backupFile: alias, target }),
    /non-empty -wal or -journal sidecar|standalone snapshot/,
  );
  assert.equal(fs.existsSync(target), false);
  assert.ok(fs.statSync(`${live}-wal`).size > 0, 'the live WAL must be left untouched');
  closeDb();
});

test('database, WAL and backup/restore files are owner-only on POSIX', async (t) => {
  if (process.platform === 'win32') {
    t.skip('Windows does not expose POSIX ownership mode bits');
    return;
  }
  const dir = tempDir(t, 'gongmu-security-mode-');
  const source = path.join(dir, 'live.sqlite');
  const snapshot = path.join(dir, 'snapshot.sqlite');
  const restored = path.join(dir, 'restored.sqlite');
  const mode = (file) => fs.statSync(file).mode & 0o777;
  const live = openDatabase(source);
  t.after(() => {
    try {
      live.close();
    } catch {
      // Already closed by the test body.
    }
  });
  seedDemo(live);
  assert.equal(mode(source), 0o600);
  if (fs.existsSync(`${source}-wal`)) assert.equal(mode(`${source}-wal`), 0o600);
  if (fs.existsSync(`${source}-shm`)) assert.equal(mode(`${source}-shm`), 0o600);
  await backupDatabase({ source, destination: snapshot });
  assert.equal(mode(snapshot), 0o600);
  if (fs.existsSync(`${snapshot}-wal`)) assert.equal(mode(`${snapshot}-wal`), 0o600);
  if (fs.existsSync(`${snapshot}-shm`)) assert.equal(mode(`${snapshot}-shm`), 0o600);
  live.close();
  restoreDatabase({ backupFile: snapshot, target: restored });
  assert.equal(mode(restored), 0o600);
  assert.equal(readAnnouncement(restored).length > 0, true);
});

function startOtpWorker(dbPath, phone) {
  const child = spawn(process.execPath, [WORKER_PATH, dbPath, phone], {
    stdio: ['pipe', 'pipe', 'inherit'],
  });
  let stdout = '';
  child.stdout.setEncoding('utf8');
  child.stdout.on('data', (chunk) => {
    stdout += chunk;
  });
  const done = new Promise((resolve, reject) => {
    child.on('error', reject);
    child.on('close', (code) => resolve({ code, stdout }));
  });
  const ready = new Promise((resolve, reject) => {
    const deadline = Date.now() + 20_000;
    const timer = setInterval(() => {
      if (stdout.includes('ready')) {
        clearInterval(timer);
        resolve();
      } else if (child.exitCode !== null) {
        clearInterval(timer);
        reject(new Error(`OTP worker exited before ready (${child.exitCode}): ${stdout}`));
      } else if (Date.now() > deadline) {
        clearInterval(timer);
        reject(new Error(`timed out waiting for OTP worker: ${stdout}`));
      }
    }, 10);
  });
  return { child, ready, done };
}

test('a cross-process burst of wrong OTP guesses is serialized at the five-attempt cap', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const phone = '13900000551';
  const sent = await app.request('POST', '/api/v1/auth/otp/request', { body: { phone } });
  assert.equal(sent.status, 200, sent.text);

  const workers = [];
  try {
    for (let i = 0; i < 12; i += 1) {
      const worker = startOtpWorker(app.config.databasePath, phone);
      workers.push(worker);
      await worker.ready;
    }
    // Release all independent processes at the same moment. Before the fix the
    // attempts read + increment were not atomic, so most of them observed the
    // same low attempt count and the challenge accepted far more than five
    // wrong guesses. Each worker tests exactly one guess.
    for (const worker of workers) worker.child.stdin.write('go\n');
    const results = await Promise.all(workers.map((worker) => worker.done));
    const parsed = results.map((result) => {
      const lines = result.stdout.split('\n').filter(Boolean);
      assert.equal(result.code, 0, result.stdout);
      return JSON.parse(lines[lines.length - 1]);
    });
    const counts = {};
    for (const item of parsed) counts[item.code] = (counts[item.code] || 0) + 1;
    assert.equal(counts.OTP_INVALID, 4, JSON.stringify(counts));
    assert.equal(counts.OTP_TOO_MANY_ATTEMPTS, 8, JSON.stringify(counts));
    const stored = app.db
      .prepare("SELECT attempts FROM otp_codes WHERE phone = ? AND purpose = 'login'")
      .get(phone);
    assert.equal(Number(stored.attempts), 5);

    // The correct code is now unusable: the burst neither reset the counter nor
    // left a fresh challenge behind.
    const blocked = await app.request('POST', '/api/v1/auth/otp/verify', {
      body: { phone, code: sent.json.data.devCode },
    });
    assert.equal(blocked.status, 429, blocked.text);
    assert.equal(blocked.json.error.code, 'OTP_TOO_MANY_ATTEMPTS');
    assert.equal((await app.request('POST', '/api/v1/auth/otp/verify', {
      body: { phone, code: sent.json.data.devCode },
    })).status, 429);
  } finally {
    for (const worker of workers) {
      if (worker.child.exitCode === null) worker.child.kill();
    }
  }
});
