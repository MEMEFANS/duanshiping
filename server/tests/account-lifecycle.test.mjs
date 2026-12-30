import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { DatabaseSync } from 'node:sqlite';
import test from 'node:test';
import { MIGRATIONS, openDatabase, schemaVersion } from '../src/db.mjs';
import {
  ADMIN_PHONE,
  createAndApprove,
  login,
  loginAdmin,
  startTestServer,
} from './helpers.mjs';

test('authenticated self-export includes only the caller-owned data and no auth secrets or other buyers', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const { request } = app;
  const admin = await loginAdmin(request);
  const creator = await login(request, '13900000301', { nickname: '导出创作者', handle: 'export_creator' });
  const user = await login(request, '13900000302', {
    nickname: '导出幕友',
    handle: 'export_user',
    bio: '这是一份导出测试简介。',
  });
  const other = await login(request, '13900000303', { nickname: '另一位买家' });
  const project = await createAndApprove(request, creator.token, admin.token, {
    title: '导出测试项目',
    slug: 'export-test-project',
  });

  const support = await request('POST', `/api/v1/projects/${project.id}/support`, {
    token: user.token,
    body: {
      tierId: project.tiers[1].id,
      message: '这是导出订单留言',
      idempotencyKey: 'export-order-key-1',
    },
  });
  assert.equal(support.status, 201, support.text);
  const otherSupport = await request('POST', `/api/v1/projects/${project.id}/support`, {
    token: other.token,
    body: { amount: 10, message: '别人的订单不应出现在导出里', idempotencyKey: 'other-export-order-key' },
  });
  assert.equal(otherSupport.status, 201, otherSupport.text);
  assert.equal(
    (await request('PUT', `/api/v1/projects/${project.id}/favorite`, { token: user.token })).status,
    200,
  );
  assert.equal(
    (await request('PUT', `/api/v1/creators/${creator.user.id}/follow`, { token: user.token })).status,
    200,
  );
  assert.equal(
    (await request('PUT', `/api/v1/projects/${project.id}/follow-series`, { token: user.token })).status,
    200,
  );
  assert.equal(
    (await request('PUT', `/api/v1/projects/${project.id}/watch-history`, {
      token: user.token,
      body: { clipKey: 'ep-1', positionMs: 4321 },
    })).status,
    200,
  );
  const creatorComment = await request('POST', `/api/v1/projects/${project.id}/comments`, {
    token: creator.token,
    body: { content: '创作者自己的留言。' },
  });
  assert.equal(creatorComment.status, 201);
  const creatorCommentId = creatorComment.json.data.comment.id;
  assert.equal(
    (await request('POST', `/api/v1/comments/${creatorCommentId}/like`, { token: user.token })).status,
    200,
  );
  const userComment = await request('POST', `/api/v1/projects/${project.id}/comments`, {
    token: user.token,
    body: { content: '导出用户自己的留言。' },
  });
  assert.equal(userComment.status, 201);
  assert.equal(
    (await request('POST', `/api/v1/comments/${creatorCommentId}/replies`, {
      token: user.token,
      body: { content: '导出用户自己的回复。' },
    })).status,
    201,
  );
  assert.equal(
    (await request('POST', `/api/v1/projects/${project.id}/reports`, {
      token: user.token,
      body: { reason: '其他', detail: '导出用户提交的举报。' },
    })).status,
    201,
  );

  assert.equal((await request('GET', '/api/v1/me/export')).status, 401);
  const exported = await request('GET', '/api/v1/me/export', { token: user.token });
  assert.equal(exported.status, 200, exported.text);
  assert.match(exported.headers.get('content-disposition') || '', /^attachment; filename="gongmu-export\.json"$/);
  const data = exported.json.data;
  assert.equal(data.formatVersion, 1);
  assert.ok(!Number.isNaN(Date.parse(data.exportedAt)));
  assert.equal(data.profile.id, user.user.id);
  assert.equal(data.profile.phone, '13900000302');
  assert.equal(data.profile.nickname, '导出幕友');
  assert.equal(data.profile.handle, '@export_user');
  assert.ok(data.creatorProfile);
  assert.equal(data.creatorProfile.studio, '');

  assert.equal(data.orders.length, 1);
  assert.equal(data.orders[0].userId, user.user.id);
  assert.equal(data.orders[0].message, '这是导出订单留言');
  assert.equal(data.orders[0].project.id, project.id);
  assert.equal(data.favorites.length, 1);
  assert.equal(data.favorites[0].project.id, project.id);
  assert.equal(data.followingCreators.length, 1);
  assert.equal(data.followingCreators[0].creatorId, creator.user.id);
  assert.equal(data.followingCreators[0].creator.nickname, '导出创作者');
  assert.equal(data.followingSeries.length, 1);
  assert.equal(data.followingSeries[0].project.id, project.id);
  assert.equal(data.watchHistory.length, 1);
  assert.equal(data.watchHistory[0].clipKey, 'ep-1');
  assert.equal(data.watchHistory[0].positionMs, 4321);
  assert.ok(data.notifications.some((item) => item.type === 'SUPPORT' && item.projectId === project.id));
  assert.equal(data.comments.length, 1);
  assert.equal(data.comments[0].content, '导出用户自己的留言。');
  assert.equal(data.replies.length, 1);
  assert.equal(data.replies[0].content, '导出用户自己的回复。');
  assert.deepEqual(data.commentLikes.map((item) => item.commentId), [creatorCommentId]);
  assert.equal(data.reports.length, 1);
  assert.equal(data.reports[0].detail, '导出用户提交的举报。');
  assert.equal(data.reports[0].project.id, project.id);
  assert.equal(data.oauthAccounts.length, 0);

  const serialized = JSON.stringify(data);
  for (const forbidden of [
    'token_hash',
    'tokenHash',
    'code_hash',
    'codeHash',
    'passwordHash',
    'sessionId',
    '别人的订单不应出现在导出里',
    ADMIN_PHONE,
    creator.user.phone,
    other.user.phone,
    user.token,
  ]) {
    assert.equal(serialized.includes(forbidden), false, `export leaked ${forbidden}`);
  }
  assert.equal(data.orders.some((order) => order.userId !== user.user.id), false);
});

test('account deletion requires an OTP for its purpose, rejects wrong codes, tombstones data and invalidates all sessions', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const { request } = app;
  const admin = await loginAdmin(request);
  const creator = await login(request, '13900000311', { nickname: '注销测试创作者' });
  const user = await login(request, '13900000312', {
    nickname: '待注销幕友',
    handle: 'delete_me_user',
    bio: '注销之前的简介。',
  });
  const project = await createAndApprove(request, creator.token, admin.token, {
    title: '注销测试主项目',
    slug: 'delete-main-project',
  });
  const ownedProject = await createAndApprove(request, user.token, admin.token, {
    title: '待注销用户的项目',
    slug: 'delete-owned-project',
  });
  const support = await request('POST', `/api/v1/projects/${project.id}/support`, {
    token: user.token,
    body: {
      tierId: project.tiers[1].id,
      message: '注销前的订单留言',
      idempotencyKey: 'delete-order-key-1',
    },
  });
  assert.equal(support.status, 201, support.text);
  const otherSession = await login(request, '13900000312');
  assert.notEqual(otherSession.token, user.token);
  assert.equal(
    (await request('PUT', `/api/v1/projects/${project.id}/favorite`, { token: user.token })).status,
    200,
  );
  assert.equal(
    (await request('PUT', `/api/v1/creators/${creator.user.id}/follow`, { token: user.token })).status,
    200,
  );
  assert.equal(
    (await request('PUT', `/api/v1/projects/${project.id}/follow-series`, { token: user.token })).status,
    200,
  );
  assert.equal(
    (await request('PUT', `/api/v1/projects/${project.id}/watch-history`, {
      token: user.token,
      body: { clipKey: 'ep-1', positionMs: 1000 },
    })).status,
    200,
  );
  const creatorComment = await request('POST', `/api/v1/projects/${project.id}/comments`, {
    token: creator.token,
    body: { content: '创作者等待回复的留言。' },
  });
  assert.equal(creatorComment.status, 201);
  assert.equal(
    (await request('POST', `/api/v1/comments/${creatorComment.json.data.comment.id}/like`, {
      token: user.token,
    })).status,
    200,
  );
  assert.equal(
    (await request('POST', `/api/v1/comments/${creatorComment.json.data.comment.id}/replies`, {
      token: user.token,
      body: { content: '注销前留下的回复。' },
    })).status,
    201,
  );
  assert.equal(
    (await request('POST', `/api/v1/projects/${project.id}/comments`, {
      token: user.token,
      body: { content: '注销前留下的留言。' },
    })).status,
    201,
  );
  assert.equal(
    (await request('POST', `/api/v1/projects/${project.id}/reports`, {
      token: user.token,
      body: { reason: '其他', detail: '注销前提交的举报。' },
    })).status,
    201,
  );

  const requested = await request('POST', '/api/v1/me/deletion/request', {
    token: user.token,
    body: {},
  });
  assert.equal(requested.status, 200, requested.text);
  assert.equal(requested.json.data.requested, true);
  assert.equal(requested.json.data.purpose, 'account_delete');
  assert.equal(requested.json.data.devCode, '123456');
  assert.ok(requested.json.data.expiresInSeconds > 0);
  assert.equal(requested.json.data.resendAfterSeconds, 0);
  assert.equal(
    Number(
      app.db
        .prepare("SELECT COUNT(*) AS c FROM otp_codes WHERE phone = ? AND purpose = 'account_delete'")
        .get('13900000312').c,
    ),
    1,
  );

  // A deletion code cannot be replayed as a login code: purposes are separated.
  const wrongPurpose = await request('POST', '/api/v1/auth/otp/verify', {
    body: { phone: '13900000312', code: '123456' },
  });
  assert.equal(wrongPurpose.status, 400);
  assert.equal(wrongPurpose.json.error.code, 'OTP_INVALID');

  const wrongCode = await request('POST', '/api/v1/me/deletion/confirm', {
    token: user.token,
    body: { code: '000000' },
  });
  assert.equal(wrongCode.status, 400);
  assert.equal(wrongCode.json.error.code, 'OTP_INVALID');
  assert.equal(wrongCode.json.error.details.attemptsRemaining, 4);
  assert.equal((await request('GET', '/api/v1/me', { token: user.token })).status, 200);
  assert.equal((await request('GET', '/api/v1/me', { token: otherSession.token })).status, 200);
  assert.equal(
    app.db.prepare('SELECT status FROM users WHERE id = ?').get(user.user.id).status,
    'active',
  );

  const confirmed = await request('POST', '/api/v1/me/deletion/confirm', {
    token: user.token,
    body: { code: '123456' },
  });
  assert.equal(confirmed.status, 200, confirmed.text);
  assert.equal(confirmed.json.data.deleted, true);
  assert.ok(confirmed.json.data.deletedAt);
  assert.equal((await request('GET', '/api/v1/me', { token: user.token })).status, 401);
  assert.equal((await request('GET', '/api/v1/me', { token: otherSession.token })).status, 401);
  assert.equal((await request('GET', '/api/v1/me/export', { token: user.token })).status, 401);

  const tombstone = app.db.prepare('SELECT * FROM users WHERE id = ?').get(user.user.id);
  assert.equal(tombstone.status, 'deleted');
  assert.equal(tombstone.role, 'user');
  assert.equal(tombstone.phone, null);
  assert.equal(tombstone.nickname, '已注销用户');
  assert.equal(tombstone.handle, null);
  assert.equal(tombstone.avatar_color, '#6F9B6A');
  assert.equal(tombstone.bio, '');
  assert.equal(tombstone.phone_verified_at, null);
  assert.equal(Number(tombstone.profile_completed), 0);
  assert.equal(tombstone.deleted_at, confirmed.json.data.deletedAt);

  const count = (sql, ...params) => Number(app.db.prepare(sql).get(...params).c);
  assert.equal(count('SELECT COUNT(*) AS c FROM sessions WHERE user_id = ?', user.user.id), 0);
  assert.equal(count('SELECT COUNT(*) AS c FROM creator_profiles WHERE user_id = ?', user.user.id), 0);
  assert.equal(count('SELECT COUNT(*) AS c FROM favorites WHERE user_id = ?', user.user.id), 0);
  assert.equal(
    count('SELECT COUNT(*) AS c FROM follows WHERE user_id = ? OR creator_id = ?', user.user.id, user.user.id),
    0,
  );
  assert.equal(count('SELECT COUNT(*) AS c FROM series_follows WHERE user_id = ?', user.user.id), 0);
  assert.equal(count('SELECT COUNT(*) AS c FROM watch_history WHERE user_id = ?', user.user.id), 0);
  assert.equal(count('SELECT COUNT(*) AS c FROM notifications WHERE user_id = ?', user.user.id), 0);
  assert.equal(count('SELECT COUNT(*) AS c FROM comment_likes WHERE user_id = ?', user.user.id), 0);
  assert.equal(count('SELECT COUNT(*) AS c FROM otp_codes WHERE phone = ?', '13900000312'), 0);
  assert.equal(count('SELECT COUNT(*) AS c FROM otp_rate_events WHERE phone = ?', '13900000312'), 0);

  const order = app.db
    .prepare('SELECT user_id, project_id, amount, status, message FROM orders WHERE id = ?')
    .get(support.json.data.order.id);
  assert.equal(order.user_id, user.user.id);
  assert.equal(order.project_id, project.id);
  assert.equal(order.amount, 100);
  assert.equal(order.status, 'paid');
  assert.equal(order.message, null);

  assert.equal(count('SELECT COUNT(*) AS c FROM comments WHERE user_id = ?', user.user.id), 1);
  assert.equal(count('SELECT COUNT(*) AS c FROM replies WHERE user_id = ?', user.user.id), 1);
  const filedReport = app.db
    .prepare("SELECT reporter_id FROM reports WHERE project_id = ? AND reason = '其他'")
    .get(project.id);
  assert.equal(filedReport.reporter_id, null);
  assert.equal(
    count(
      "SELECT COUNT(*) AS c FROM audit_logs WHERE action = 'account.delete' AND entity_id = ? AND actor_id IS NULL",
      user.user.id,
    ),
    1,
  );

  const comments = await request('GET', `/api/v1/projects/${project.slug}/comments`);
  assert.equal(comments.status, 200);
  const retainedComment = comments.json.data.items.find((item) => item.content === '注销前留下的留言。');
  assert.ok(retainedComment);
  assert.equal(retainedComment.author.id, user.user.id);
  assert.equal(retainedComment.author.nickname, '已注销用户');
  assert.equal(retainedComment.author.handle, null);
  const retainedReply = comments.json.data.items
    .find((item) => item.id === creatorComment.json.data.comment.id)
    .replies.find((reply) => reply.content === '注销前留下的回复。');
  assert.equal(retainedReply.author.nickname, '已注销用户');

  const ownedAfter = await request('GET', `/api/v1/projects/${ownedProject.slug}`);
  assert.equal(ownedAfter.status, 200);
  assert.equal(ownedAfter.json.data.project.creator.id, user.user.id);
  assert.equal(ownedAfter.json.data.project.creator.nickname, '已注销用户');
  assert.equal(ownedAfter.json.data.project.creator.handle, null);
  assert.equal((await request('GET', `/api/v1/creators/${user.user.id}`)).status, 404);
  assert.equal((await request('GET', `/api/v1/projects/${project.slug}`)).status, 200);

  const deletedUsers = await request('GET', '/api/v1/admin/users?status=deleted&limit=100', {
    token: admin.token,
  });
  assert.equal(deletedUsers.status, 200, deletedUsers.text);
  const deletedRow = deletedUsers.json.data.items.find((item) => item.id === user.user.id);
  assert.ok(deletedRow);
  assert.equal(deletedRow.status, 'deleted');
  assert.equal(deletedRow.phone, null);
  const reactivateDeleted = await request('POST', `/api/v1/admin/users/${user.user.id}/status`, {
    token: admin.token,
    body: { status: 'active' },
  });
  assert.equal(reactivateDeleted.status, 409);
  assert.equal(reactivateDeleted.json.error.code, 'ACCOUNT_DELETED');

  // The original unique identifiers are freed for a genuinely new account.
  const reborn = await login(request, '13900000312', { nickname: '重新注册的新幕友' });
  assert.notEqual(reborn.user.id, user.user.id);
  const reusedHandle = await request('PATCH', '/api/v1/me', {
    token: reborn.token,
    body: { handle: 'delete_me_user' },
  });
  assert.equal(reusedHandle.status, 200, reusedHandle.text);
  assert.equal(reusedHandle.json.data.user.handle, '@delete_me_user');
});

test('deletion protects admins, requires a bound phone, and shares the OTP attempt cap', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const { request } = app;
  const admin = await loginAdmin(request);
  const adminDeletion = await request('POST', '/api/v1/me/deletion/request', {
    token: admin.token,
    body: {},
  });
  assert.equal(adminDeletion.status, 409);
  assert.equal(adminDeletion.json.error.code, 'ADMIN_ACCOUNT_PROTECTED');
  assert.equal(
    Number(
      app.db
        .prepare("SELECT COUNT(*) AS c FROM otp_codes WHERE purpose = 'account_delete'")
        .get().c,
    ),
    0,
  );

  const noPhoneId = 'usr_delete_no_phone';
  const now = new Date().toISOString();
  app.db
    .prepare(
      `INSERT INTO users
        (id, phone, nickname, handle, avatar_color, bio, role, status,
         phone_verified_at, profile_completed, created_at, updated_at, deleted_at)
       VALUES (?, NULL, '无手机用户', NULL, '#F25A36', '', 'user', 'active', NULL, 1, ?, ?, NULL)`,
    )
    .run(noPhoneId, now, now);
  const noPhoneSession = app.services.auth.issueSession(noPhoneId, 'Test deletion check');
  const noPhoneDeletion = await request('POST', '/api/v1/me/deletion/request', {
    token: noPhoneSession.token,
    body: {},
  });
  assert.equal(noPhoneDeletion.status, 409);
  assert.equal(noPhoneDeletion.json.error.code, 'PHONE_REQUIRED_FOR_DELETION');

  const user = await login(request, '13900000313', { nickname: '注销次数测试' });
  const requested = await request('POST', '/api/v1/me/deletion/request', {
    token: user.token,
    body: {},
  });
  assert.equal(requested.status, 200);
  for (let i = 0; i < 4; i += 1) {
    const wrong = await request('POST', '/api/v1/me/deletion/confirm', {
      token: user.token,
      body: { code: '000000' },
    });
    assert.equal(wrong.status, 400);
    assert.equal(wrong.json.error.details.attemptsRemaining, 4 - i);
  }
  const fifth = await request('POST', '/api/v1/me/deletion/confirm', {
    token: user.token,
    body: { code: '000000' },
  });
  assert.equal(fifth.status, 429);
  assert.equal(fifth.json.error.code, 'OTP_TOO_MANY_ATTEMPTS');
  const capped = await request('POST', '/api/v1/me/deletion/confirm', {
    token: user.token,
    body: { code: '123456' },
  });
  assert.equal(capped.status, 429);
  assert.equal(capped.json.error.code, 'OTP_TOO_MANY_ATTEMPTS');
  assert.equal((await request('GET', '/api/v1/me', { token: user.token })).status, 200);
  assert.equal(
    app.db.prepare('SELECT status FROM users WHERE id = ?').get(user.user.id).status,
    'active',
  );

  // A fresh OTP replaces the exhausted challenge and allows the deletion.
  assert.equal(
    (await request('POST', '/api/v1/me/deletion/request', { token: user.token, body: {} })).status,
    200,
  );
  const confirmed = await request('POST', '/api/v1/me/deletion/confirm', {
    token: user.token,
    body: { code: '123456' },
  });
  assert.equal(confirmed.status, 200, confirmed.text);
  assert.equal(confirmed.json.data.deleted, true);
});

test('migration v2 upgrades a v1 database in place with deleted status and intact foreign keys', (t) => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'gongmu-migration-v2-'));
  t.after(() => fs.rmSync(dir, { recursive: true, force: true }));
  const dbPath = path.join(dir, 'v1.sqlite');
  const now = new Date().toISOString();
  const v1 = new DatabaseSync(dbPath);
  try {
    v1.exec('PRAGMA foreign_keys = ON');
    v1.exec('CREATE TABLE schema_migrations (version INTEGER PRIMARY KEY, name TEXT NOT NULL, applied_at TEXT NOT NULL)');
    v1.exec(MIGRATIONS[0].sql);
    v1.prepare('INSERT INTO schema_migrations (version, name, applied_at) VALUES (1, ?, ?)').run(
      MIGRATIONS[0].name,
      now,
    );
    v1.prepare(
      `INSERT INTO users
        (id, phone, nickname, handle, avatar_color, bio, role, status,
         phone_verified_at, profile_completed, created_at, updated_at)
       VALUES ('usr_migrate', '13900000350', '迁移测试用户', NULL, '#F25A36', '', 'user', 'active', NULL, 1, ?, ?)`,
    ).run(now, now);
    v1.prepare(
      `INSERT INTO sessions
        (id, user_id, token_hash, expires_at, revoked_at, created_at, last_seen_at, device)
       VALUES ('ses_migrate', 'usr_migrate', ?, ?, NULL, ?, ?, '')`,
    ).run('a'.repeat(64), new Date(Date.now() + 86400000).toISOString(), now, now);
  } finally {
    v1.close();
  }

  const upgraded = openDatabase(dbPath);
  try {
    assert.equal(schemaVersion(upgraded), 2);
    assert.equal(upgraded.prepare('SELECT nickname FROM users WHERE id = ?').get('usr_migrate').nickname, '迁移测试用户');
    assert.equal(upgraded.prepare('SELECT COUNT(*) AS c FROM sessions WHERE user_id = ?').get('usr_migrate').c, 1);
    assert.deepEqual(upgraded.prepare('PRAGMA foreign_key_check').all(), []);
    assert.throws(
      () =>
        upgraded
          .prepare(
            `INSERT INTO sessions
              (id, user_id, token_hash, expires_at, revoked_at, created_at, last_seen_at, device)
             VALUES ('ses_orphan', 'usr_missing', ?, ?, NULL, ?, ?, '')`,
          )
          .run('b'.repeat(64), new Date(Date.now() + 86400000).toISOString(), now, now),
      /FOREIGN KEY constraint failed/,
    );
    upgraded.prepare("UPDATE users SET status = 'deleted', deleted_at = ? WHERE id = ?").run(now, 'usr_migrate');
    assert.equal(upgraded.prepare('SELECT status FROM users WHERE id = ?').get('usr_migrate').status, 'deleted');
  } finally {
    upgraded.close();
  }
});
