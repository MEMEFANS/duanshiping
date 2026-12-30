import assert from 'node:assert/strict';
import test from 'node:test';
import {
  createAndApprove,
  createProject,
  login,
  loginAdmin,
  projectPayload,
  startTestServer,
} from './helpers.mjs';

test('favorites, creator follows, series follows, public creator profile and creator-profile fields', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const { request } = app;
  const admin = await loginAdmin(request);
  const creator = await login(request, '13900000041', { nickname: '灯火创作者', handle: 'lamp_creator' });
  const fan = await login(request, '13900000042', { nickname: '关注者甲' });
  const other = await login(request, '13900000043', { nickname: '关注者乙' });
  const project = await createAndApprove(request, creator.token, admin.token, {
    title: '灯火收藏测试',
    slug: 'lamp-favorite-test',
  });

  let creatorPage = await request('GET', `/api/v1/creators/${creator.user.id}`);
  assert.equal(creatorPage.status, 200);
  assert.equal(creatorPage.json.data.nickname, '灯火创作者');
  assert.equal(creatorPage.json.data.handle, '@lamp_creator');
  assert.equal(creatorPage.json.data.followersCount, 0);
  assert.equal(creatorPage.json.data.followingCount, 0);
  assert.equal(creatorPage.json.data.projectCount, 1);
  assert.equal(creatorPage.json.data.projects.length, 1);
  assert.equal(creatorPage.json.data.projects[0].id, project.id);
  assert.equal(creatorPage.json.data.isFollowing, false);
  assert.equal('phone' in creatorPage.json.data, false);
  assert.equal('role' in creatorPage.json.data, false);
  assert.equal(creatorPage.text.includes(creator.user.phone), false);

  for (let i = 0; i < 2; i += 1) {
    const fav = await request('PUT', `/api/v1/projects/${project.id}/favorite`, { token: fan.token });
    assert.equal(fav.status, 200);
    assert.equal(fav.json.data.favorited, true);
  }
  let favorites = await request('GET', '/api/v1/me/favorites', { token: fan.token });
  assert.equal(favorites.status, 200);
  assert.equal(favorites.json.data.total, 1);
  assert.equal(favorites.json.data.items[0].id, project.id);
  const noFavorites = await request('GET', '/api/v1/me/favorites', { token: other.token });
  assert.equal(noFavorites.json.data.total, 0);

  const followed = await request('PUT', `/api/v1/creators/${creator.user.id}/follow`, { token: fan.token });
  assert.equal(followed.status, 200, followed.text);
  assert.equal(followed.json.data.following, true);
  assert.equal(followed.json.data.followersCount, 1);
  const followedAgain = await request('PUT', `/api/v1/creators/${creator.user.id}/follow`, { token: fan.token });
  assert.equal(followedAgain.json.data.followersCount, 1);
  const selfFollow = await request('PUT', `/api/v1/creators/${creator.user.id}/follow`, {
    token: creator.token,
  });
  assert.equal(selfFollow.status, 400);
  assert.equal(selfFollow.json.error.code, 'CANNOT_FOLLOW_SELF');
  const missingCreator = await request('PUT', '/api/v1/creators/usr_missing/follow', { token: fan.token });
  assert.equal(missingCreator.status, 404);
  assert.equal(missingCreator.json.error.code, 'CREATOR_NOT_FOUND');

  creatorPage = await request('GET', `/api/v1/creators/${creator.user.id}`, { token: fan.token });
  assert.equal(creatorPage.json.data.isFollowing, true);
  assert.equal(creatorPage.json.data.followersCount, 1);
  const following = await request('GET', '/api/v1/me/following/creators', { token: fan.token });
  assert.equal(following.status, 200);
  assert.equal(following.json.data.total, 1);
  assert.equal(following.json.data.items[0].id, creator.user.id);
  assert.ok(following.json.data.items[0].followedAt);
  assert.equal(following.json.data.followingCount, 1);

  const otherFollow = await request('PUT', `/api/v1/creators/${creator.user.id}/follow`, { token: other.token });
  assert.equal(otherFollow.json.data.followersCount, 2);
  const unfollow = await request('DELETE', `/api/v1/creators/${creator.user.id}/follow`, { token: fan.token });
  assert.equal(unfollow.status, 200);
  assert.equal(unfollow.json.data.followersCount, 1);
  assert.equal(
    (await request('GET', '/api/v1/me/following/creators', { token: fan.token })).json.data.total,
    0,
  );

  for (let i = 0; i < 2; i += 1) {
    const series = await request('PUT', `/api/v1/projects/${project.id}/follow-series`, {
      token: fan.token,
    });
    assert.equal(series.status, 200);
    assert.equal(series.json.data.following, true);
  }
  let followingSeries = await request('GET', '/api/v1/me/following/series', { token: fan.token });
  assert.equal(followingSeries.status, 200);
  assert.equal(followingSeries.json.data.total, 1);
  assert.equal(followingSeries.json.data.items[0].id, project.id);
  assert.ok(followingSeries.json.data.items[0].followedAt);
  const unfollowSeries = await request('DELETE', `/api/v1/projects/${project.id}/follow-series`, {
    token: fan.token,
  });
  assert.equal(unfollowSeries.status, 200);
  assert.equal(unfollowSeries.json.data.following, false);
  followingSeries = await request('GET', '/api/v1/me/following/series', { token: fan.token });
  assert.equal(followingSeries.json.data.total, 0);

  const profile = await request('PATCH', '/api/v1/me/creator-profile', {
    token: creator.token,
    body: { studio: '灯火工作室', specialty: '都市治愈' },
  });
  assert.equal(profile.status, 200, profile.text);
  assert.equal(profile.json.data.creatorProfile.studio, '灯火工作室');
  assert.equal(profile.json.data.creatorProfile.specialty, '都市治愈');
  const cannotVerify = await request('PATCH', '/api/v1/me/creator-profile', {
    token: creator.token,
    body: { verified: true },
  });
  assert.equal(cannotVerify.status, 400);
  assert.equal(cannotVerify.json.error.code, 'FIELD_NOT_ALLOWED');
  creatorPage = await request('GET', `/api/v1/creators/${creator.user.id}`);
  assert.equal(creatorPage.json.data.studio, '灯火工作室');
  assert.equal(creatorPage.json.data.specialty, '都市治愈');
  assert.equal(creatorPage.json.data.verified, false);

  const unfavorite = await request('DELETE', `/api/v1/projects/${project.id}/favorite`, { token: fan.token });
  assert.equal(unfavorite.status, 200);
  assert.equal(unfavorite.json.data.favorited, false);
  favorites = await request('GET', '/api/v1/me/favorites', { token: fan.token });
  assert.equal(favorites.json.data.total, 0);
});

test('watch history upserts one row per clip and safely keeps the latest 24 entries', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const { request } = app;
  const admin = await loginAdmin(request);
  const creator = await login(request, '13900000044', { nickname: '观看发起人' });
  const viewer = await login(request, '13900000045', { nickname: '追剧幕友' });
  const project = await createAndApprove(request, creator.token, admin.token, {
    title: '观看记录测试',
  });

  const first = await request('PUT', `/api/v1/projects/${project.id}/watch-history`, {
    token: viewer.token,
    body: { clipKey: 'ep-1', positionMs: 1200 },
  });
  assert.equal(first.status, 200, first.text);
  assert.equal(first.json.data.entry.clipKey, 'ep-1');
  assert.equal(first.json.data.entry.positionMs, 1200);
  const updated = await request('PUT', `/api/v1/projects/${project.id}/watch-history`, {
    token: viewer.token,
    body: { clipKey: 'ep-1', positionMs: 2800 },
  });
  assert.equal(updated.status, 200);
  let history = await request('GET', '/api/v1/me/watch-history', { token: viewer.token });
  assert.equal(history.status, 200);
  assert.equal(history.json.data.total, 1);
  assert.equal(history.json.data.items[0].positionMs, 2800);
  assert.equal(history.json.data.items[0].project.id, project.id);
  // Deliberately keep the loop fast enough to exercise same-millisecond updates.
  for (let i = 0; i < 25; i += 1) {
    const entry = await request('PUT', `/api/v1/projects/${project.id}/watch-history`, {
      token: viewer.token,
      body: { clipKey: `clip-${i}`, positionMs: 100 + i },
    });
    assert.equal(entry.status, 200);
  }
  history = await request('GET', '/api/v1/me/watch-history', { token: viewer.token });
  assert.equal(history.json.data.items.length, 24);
  assert.equal(history.json.data.total, 24);
  const keys = history.json.data.items.map((item) => item.clipKey);
  assert.equal(keys.includes('clip-24'), true);
  assert.equal(keys.includes('ep-1'), false);
  assert.equal(keys.includes('clip-0'), false);

  // Re-upserting an old key protects it from the same-timestamp trim.
  const replayed = await request('PUT', `/api/v1/projects/${project.id}/watch-history`, {
    token: viewer.token,
    body: { clipKey: 'clip-0', positionMs: 8888 },
  });
  assert.equal(replayed.status, 200);
  history = await request('GET', '/api/v1/me/watch-history', { token: viewer.token });
  assert.equal(history.json.data.items.length, 24);
  const refreshed = history.json.data.items.find((item) => item.clipKey === 'clip-0');
  assert.ok(refreshed);
  assert.equal(refreshed.positionMs, 8888);
  assert.equal(history.json.data.items.some((item) => item.clipKey === 'clip-1'), false);

  for (const body of [{ clipKey: 'bad key', positionMs: 1 }, { clipKey: 'ok', positionMs: -1 }]) {
    const invalid = await request('PUT', `/api/v1/projects/${project.id}/watch-history`, {
      token: viewer.token,
      body,
    });
    assert.equal(invalid.status, 400);
    assert.equal(invalid.json.error.code, 'VALIDATION_ERROR');
  }
  const pending = await createProject(request, creator.token, { title: '未公开观看测试' });
  const hidden = await request('PUT', `/api/v1/projects/${pending.json.data.project.id}/watch-history`, {
    token: viewer.token,
    body: { clipKey: 'ep-1', positionMs: 1 },
  });
  assert.equal(hidden.status, 404);
  assert.equal(hidden.json.error.code, 'PROJECT_NOT_FOUND');
});

test('comments, like toggle, replies, moderation queue, reply notifications, read/read-all and reports handling', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const { request } = app;
  const admin = await loginAdmin(request);
  const creator = await login(request, '13900000046', { nickname: '互动发起人' });
  const commenter = await login(request, '13900000047', { nickname: '留言幕友' });
  const replier = await login(request, '13900000048', { nickname: '回复幕友' });
  const outsider = await login(request, '13900000049', { nickname: '举报幕友' });
  const project = await createAndApprove(request, creator.token, admin.token, {
    title: '评论互动测试',
    slug: 'comment-interaction-test',
  });

  const invalidComment = await request('POST', `/api/v1/projects/${project.id}/comments`, {
    token: commenter.token,
    body: { content: 'x' },
  });
  assert.equal(invalidComment.status, 400);
  assert.equal(invalidComment.json.error.details.field, 'content');
  const longComment = await request('POST', `/api/v1/projects/${project.id}/comments`, {
    token: commenter.token,
    body: { content: 'x'.repeat(281) },
  });
  assert.equal(longComment.status, 400);
  const adminField = await request('POST', `/api/v1/projects/${project.id}/comments`, {
    token: commenter.token,
    body: { content: '正常长度留言', isAdmin: true },
  });
  assert.equal(adminField.status, 400);
  assert.equal(adminField.json.error.code, 'FIELD_NOT_ALLOWED');

  const created = await request('POST', `/api/v1/projects/${project.id}/comments`, {
    token: commenter.token,
    body: { content: '非常期待这部作品。' },
  });
  assert.equal(created.status, 201, created.text);
  const comment = created.json.data.comment;
  assert.equal(comment.content, '非常期待这部作品。');
  assert.equal(comment.author.nickname, '留言幕友');
  assert.equal(comment.likeCount, 0);
  assert.equal(comment.likedByMe, false);
  assert.equal('isAdmin' in comment, false);
  assert.equal('role' in comment.author, false);

  let listed = await request('GET', `/api/v1/projects/${project.slug}/comments`);
  assert.equal(listed.status, 200);
  assert.equal(listed.json.data.total, 1);
  assert.equal(listed.json.data.items[0].id, comment.id);
  assert.equal(listed.json.data.items[0].likedByMe, false);
  assert.deepEqual(listed.json.data.items[0].replies, []);

  const liked = await request('POST', `/api/v1/comments/${comment.id}/like`, { token: replier.token });
  assert.equal(liked.status, 200);
  assert.equal(liked.json.data.liked, true);
  assert.equal(liked.json.data.likeCount, 1);
  const unliked = await request('POST', `/api/v1/comments/${comment.id}/like`, { token: replier.token });
  assert.equal(unliked.json.data.liked, false);
  assert.equal(unliked.json.data.likeCount, 0);
  const likedAgain = await request('POST', `/api/v1/comments/${comment.id}/like`, { token: replier.token });
  assert.equal(likedAgain.json.data.liked, true);
  listed = await request('GET', `/api/v1/projects/${project.slug}/comments`, { token: replier.token });
  assert.equal(listed.json.data.items[0].likeCount, 1);
  assert.equal(listed.json.data.items[0].likedByMe, true);
  const anonListed = await request('GET', `/api/v1/projects/${project.slug}/comments`);
  assert.equal(anonListed.json.data.items[0].likedByMe, false);
  const missingLike = await request('POST', '/api/v1/comments/cmt_missing/like', { token: replier.token });
  assert.equal(missingLike.status, 404);
  assert.equal(missingLike.json.error.code, 'COMMENT_NOT_FOUND');

  const reply = await request('POST', `/api/v1/comments/${comment.id}/replies`, {
    token: replier.token,
    body: { content: '我也这么觉得，一起等开播。' },
  });
  assert.equal(reply.status, 201, reply.text);
  assert.equal(reply.json.data.reply.parentCommentId, comment.id);
  assert.equal(reply.json.data.reply.author.nickname, '回复幕友');
  const secondReply = await request('POST', `/api/v1/comments/${comment.id}/replies`, {
    token: outsider.token,
    body: { content: '再补一句，期待更新。' },
  });
  assert.equal(secondReply.status, 201, secondReply.text);
  listed = await request('GET', `/api/v1/projects/${project.slug}/comments`);
  assert.equal(listed.json.data.items.length, 1);
  assert.equal(listed.json.data.items[0].replies.length, 2);
  assert.equal(listed.json.data.items[0].replies[0].id, reply.json.data.reply.id);
  assert.equal(listed.json.data.items[0].replies[1].id, secondReply.json.data.reply.id);
  const missingParent = await request('POST', '/api/v1/comments/cmt_missing/replies', {
    token: replier.token,
    body: { content: '回复一个不存在的留言' },
  });
  assert.equal(missingParent.status, 404);

  // Local moderation blocks, queues for manual review, and never auto-publishes.
  const blocked = await request('POST', `/api/v1/projects/${project.id}/comments`, {
    token: replier.token,
    body: { content: '想了解项目可以加 微 信交流' },
  });
  assert.equal(blocked.status, 422);
  assert.equal(blocked.json.error.code, 'MODERATION_BLOCKED');
  const reviewId = blocked.json.error.details.reviewId;
  assert.ok(reviewId);
  const blockedReply = await request('POST', `/api/v1/comments/${comment.id}/replies`, {
    token: replier.token,
    body: { content: '想继续聊可以加 微 信。' },
  });
  assert.equal(blockedReply.status, 422);
  assert.equal(blockedReply.json.error.code, 'MODERATION_BLOCKED');
  const replyReviewId = blockedReply.json.error.details.reviewId;
  assert.ok(replyReviewId);
  assert.equal(
    (await request('GET', `/api/v1/projects/${project.slug}/comments`)).json.data.items.length,
    1,
  );
  const normalQueue = await request('GET', '/api/v1/admin/moderation', { token: replier.token });
  assert.equal(normalQueue.status, 403);
  let queue = await request('GET', '/api/v1/admin/moderation?status=pending', { token: admin.token });
  assert.equal(queue.status, 200, queue.text);
  const queued = queue.json.data.items.find((item) => item.id === reviewId);
  assert.ok(queued);
  assert.equal(queued.contentType, 'comment');
  assert.equal(queued.matchedTerm, '加微信');
  assert.equal(queued.status, 'pending');
  const queuedReply = queue.json.data.items.find((item) => item.id === replyReviewId);
  assert.ok(queuedReply);
  assert.equal(queuedReply.contentType, 'reply');
  const resolvedQueue = await request('POST', `/api/v1/admin/moderation/${reviewId}/resolve`, {
    token: admin.token,
    body: { approve: false },
  });
  assert.equal(resolvedQueue.status, 200, resolvedQueue.text);
  assert.equal(resolvedQueue.json.data.item.status, 'rejected');
  assert.equal(resolvedQueue.json.data.item.resolvedBy, admin.user.id);
  const resolveQueueAgain = await request('POST', `/api/v1/admin/moderation/${reviewId}/resolve`, {
    token: admin.token,
    body: { approve: true },
  });
  assert.equal(resolveQueueAgain.status, 409);
  const resolvedReplyQueue = await request(
    'POST',
    `/api/v1/admin/moderation/${replyReviewId}/resolve`,
    { token: admin.token, body: { approve: false } },
  );
  assert.equal(resolvedReplyQueue.status, 200);
  assert.equal(resolvedReplyQueue.json.data.item.status, 'rejected');
  assert.equal(
    (await request('GET', `/api/v1/projects/${project.slug}/comments`)).json.data.items.length,
    1,
  );
  queue = await request('GET', '/api/v1/admin/moderation?status=rejected', { token: admin.token });
  assert.equal(queue.json.data.items.some((item) => item.id === reviewId), true);

  // Replies notify the parent author; only the owner can mark/read their own.
  let notifications = await request('GET', '/api/v1/me/notifications', { token: commenter.token });
  assert.equal(notifications.status, 200);
  const repliesNotifs = notifications.json.data.items.filter((item) => item.type === 'REPLY');
  assert.equal(repliesNotifs.length, 2);
  assert.ok(repliesNotifs.every((item) => item.projectId === project.id && item.read === false));
  assert.equal(notifications.json.data.unreadCount, 2);
  const notificationId = repliesNotifs[0].id;
  const stolenRead = await request('POST', `/api/v1/me/notifications/${notificationId}/read`, {
    token: outsider.token,
  });
  assert.equal(stolenRead.status, 404);
  assert.equal(stolenRead.json.error.code, 'NOTIFICATION_NOT_FOUND');
  const readOne = await request('POST', `/api/v1/me/notifications/${notificationId}/read`, {
    token: commenter.token,
  });
  assert.equal(readOne.status, 200);
  assert.equal(readOne.json.data.notification.read, true);
  assert.ok(readOne.json.data.notification.readAt);
  notifications = await request('GET', '/api/v1/me/notifications', { token: commenter.token });
  assert.equal(notifications.json.data.unreadCount, 1);
  const readAll = await request('POST', '/api/v1/me/notifications/read-all', { token: commenter.token });
  assert.equal(readAll.status, 200);
  assert.equal(readAll.json.data.updated, 1);
  notifications = await request('GET', '/api/v1/me/notifications', { token: commenter.token });
  assert.equal(notifications.json.data.unreadCount, 0);
  assert.equal(notifications.json.data.items.every((item) => item.read === true), true);

  // Reports and admin handling.
  const invalidReason = await request('POST', `/api/v1/projects/${project.id}/reports`, {
    token: outsider.token,
    body: { reason: 'x'.repeat(25) },
  });
  assert.equal(invalidReason.status, 400);
  const invalidDetail = await request('POST', `/api/v1/projects/${project.id}/reports`, {
    token: outsider.token,
    body: { reason: '疑似抄袭', detail: 'x'.repeat(201) },
  });
  assert.equal(invalidDetail.status, 400);
  const report = await request('POST', `/api/v1/projects/${project.id}/reports`, {
    token: outsider.token,
    body: { reason: '疑似抄袭', detail: '请管理员核实作品原创性。' },
  });
  assert.equal(report.status, 201, report.text);
  assert.equal(report.json.data.report.status, 'pending');
  assert.equal(report.json.data.report.reporter.nickname, '举报幕友');
  assert.equal(report.json.data.report.project.id, project.id);
  const reportId = report.json.data.report.id;
  assert.equal((await request('GET', '/api/v1/admin/reports', { token: outsider.token })).status, 403);
  let reports = await request('GET', '/api/v1/admin/reports?status=pending', { token: admin.token });
  assert.equal(reports.status, 200);
  assert.ok(reports.json.data.items.some((item) => item.id === reportId));
  const resolved = await request('POST', `/api/v1/admin/reports/${reportId}/resolve`, {
    token: admin.token,
    body: { dismissed: false },
  });
  assert.equal(resolved.status, 200, resolved.text);
  assert.equal(resolved.json.data.report.status, 'resolved');
  assert.equal(resolved.json.data.report.handledBy, admin.user.id);
  assert.ok(resolved.json.data.report.handledAt);
  const resolveAgain = await request('POST', `/api/v1/admin/reports/${reportId}/resolve`, {
    token: admin.token,
    body: { dismissed: true },
  });
  assert.equal(resolveAgain.status, 409);
  assert.equal(resolveAgain.json.error.code, 'REPORT_ALREADY_HANDLED');
  const secondReport = await request('POST', `/api/v1/projects/${project.id}/reports`, {
    token: commenter.token,
    body: { reason: '其他', detail: '仅用于测试忽略。' },
  });
  const dismissed = await request(
    'POST',
    `/api/v1/admin/reports/${secondReport.json.data.report.id}/resolve`,
    { token: admin.token, body: { dismissed: true } },
  );
  assert.equal(dismissed.status, 200);
  assert.equal(dismissed.json.data.report.status, 'dismissed');

  const audit = await request('GET', '/api/v1/admin/audit-logs?limit=100', { token: admin.token });
  const actions = audit.json.data.items.map((item) => item.action);
  assert.ok(actions.includes('moderation.resolve'));
  assert.ok(actions.includes('report.resolve'));
});

test('project update broadcasts once per interested user; milestone toggle and shipping notices are owner-only', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const { request } = app;
  const admin = await loginAdmin(request);
  const creator = await login(request, '13900000050', { nickname: '通知发起人' });
  const buyer = await login(request, '13900000051', { nickname: '已支持幕友' });
  const favoriter = await login(request, '13900000052', { nickname: '收藏幕友' });
  const follower = await login(request, '13900000053', { nickname: '追剧幕友' });
  const creatorFan = await login(request, '13900000054', { nickname: '仅关注作者' });
  const project = await createAndApprove(request, creator.token, admin.token, {
    title: '通知广播测试',
    slug: 'notification-broadcast-test',
  });

  assert.equal(
    (await request('POST', `/api/v1/projects/${project.id}/support`, {
      token: buyer.token,
      body: { tierId: project.tiers[1].id, idempotencyKey: 'broadcast-order-key' },
    })).status,
    201,
  );
  for (const [token, endpoint] of [
    [buyer.token, `/api/v1/projects/${project.id}/favorite`],
    [favoriter.token, `/api/v1/projects/${project.id}/favorite`],
    [buyer.token, `/api/v1/projects/${project.id}/follow-series`],
    [follower.token, `/api/v1/projects/${project.id}/follow-series`],
  ]) {
    assert.equal((await request('PUT', endpoint, { token })).status, 200);
  }
  assert.equal(
    (await request('PUT', `/api/v1/creators/${creator.user.id}/follow`, { token: creatorFan.token })).status,
    200,
  );

  const update = await request('POST', `/api/v1/projects/${project.id}/updates`, {
    token: creator.token,
    body: { title: '首个制作进度', content: '角色设定和第一版分镜已经完成。', pinned: true },
  });
  assert.equal(update.status, 201, update.text);
  const updateEntry = update.json.data.update;
  assert.ok(updateEntry.id);
  assert.equal(updateEntry.title, '首个制作进度');
  assert.equal(updateEntry.pinned, true);
  assert.equal(updateEntry.likes, 0);
  assert.equal(update.json.data.notified, 3);
  const detail = (await request('GET', `/api/v1/projects/${project.slug}`)).json.data.project;
  assert.equal(detail.updates.length, 1);
  assert.equal(detail.updates[0].id, updateEntry.id);

  for (const token of [buyer.token, favoriter.token, follower.token]) {
    const notifications = await request('GET', '/api/v1/me/notifications', { token });
    assert.equal(notifications.json.data.items.filter((item) => item.type === 'UPDATE').length, 1);
    const hit = notifications.json.data.items.find((item) => item.type === 'UPDATE');
    assert.equal(hit.title, '《通知广播测试》有新动态');
    assert.equal(hit.body, '首个制作进度');
    assert.equal(hit.projectId, project.id);
  }
  const fanNotifications = await request('GET', '/api/v1/me/notifications', { token: creatorFan.token });
  assert.equal(fanNotifications.json.data.items.some((item) => item.type === 'UPDATE'), false);
  const nonOwnerUpdate = await request('POST', `/api/v1/projects/${project.id}/updates`, {
    token: buyer.token,
    body: { title: '越权更新', content: '普通用户不能发布项目动态。' },
  });
  assert.equal(nonOwnerUpdate.status, 403);
  const badUpdate = await request('POST', `/api/v1/projects/${project.id}/updates`, {
    token: creator.token,
    body: { title: 'x', content: '内容足够长', notified: 999 },
  });
  assert.equal(badUpdate.status, 400);
  assert.equal(badUpdate.json.error.code, 'FIELD_NOT_ALLOWED');

  const firstToggle = await request('POST', `/api/v1/projects/${project.id}/milestones/ms_1/toggle`, {
    token: creator.token,
    body: {},
  });
  assert.equal(firstToggle.status, 200, firstToggle.text);
  assert.equal(firstToggle.json.data.milestone.done, true);
  assert.equal(firstToggle.json.data.milestones[0].id, 'ms_1');
  const setFalse = await request('POST', `/api/v1/projects/${project.id}/milestones/ms_1/toggle`, {
    token: creator.token,
    body: { done: false },
  });
  assert.equal(setFalse.json.data.milestone.done, false);
  const toggleNonOwner = await request('POST', `/api/v1/projects/${project.id}/milestones/ms_1/toggle`, {
    token: buyer.token,
    body: {},
  });
  assert.equal(toggleNonOwner.status, 403);
  const toggleMissing = await request('POST', `/api/v1/projects/${project.id}/milestones/ms_missing/toggle`, {
    token: creator.token,
    body: {},
  });
  assert.equal(toggleMissing.status, 404);
  assert.equal(toggleMissing.json.error.code, 'MILESTONE_NOT_FOUND');

  const shipping = await request('POST', `/api/v1/projects/${project.id}/shipping-notices`, {
    token: creator.token,
    body: { message: '首批回报预计下周寄出。' },
  });
  assert.equal(shipping.status, 200, shipping.text);
  assert.equal(shipping.json.data.notified, 1);
  const buyerNotifications = await request('GET', '/api/v1/me/notifications', { token: buyer.token });
  const shipNotif = buyerNotifications.json.data.items.find((item) => item.type === 'SHIPPING');
  assert.ok(shipNotif);
  assert.equal(shipNotif.title, '《通知广播测试》发货提醒');
  assert.equal(shipNotif.body, '首批回报预计下周寄出。');
  for (const token of [favoriter.token, follower.token, creatorFan.token]) {
    const notifications = await request('GET', '/api/v1/me/notifications', { token });
    assert.equal(notifications.json.data.items.some((item) => item.type === 'SHIPPING'), false);
  }
  const nonOwnerShipping = await request('POST', `/api/v1/projects/${project.id}/shipping-notices`, {
    token: buyer.token,
    body: { message: '普通用户不能发送发货提醒。' },
  });
  assert.equal(nonOwnerShipping.status, 403);
  const blockedShipping = await request('POST', `/api/v1/projects/${project.id}/shipping-notices`, {
    token: creator.token,
    body: { message: '请加微信领取回报。' },
  });
  assert.equal(blockedShipping.status, 422);
  assert.equal(blockedShipping.json.error.code, 'MODERATION_BLOCKED');
  const shippingReviewId = blockedShipping.json.error.details.reviewId;
  const shippingQueue = await request('GET', '/api/v1/admin/moderation?status=pending', {
    token: admin.token,
  });
  const queuedShipping = shippingQueue.json.data.items.find((item) => item.id === shippingReviewId);
  assert.ok(queuedShipping);
  assert.equal(queuedShipping.contentType, 'shipping_notice');
  const resolvedShipping = await request(
    'POST',
    `/api/v1/admin/moderation/${shippingReviewId}/resolve`,
    { token: admin.token, body: { approve: false } },
  );
  assert.equal(resolvedShipping.status, 200);

  const analytics = await request('GET', `/api/v1/projects/${project.id}/analytics`, {
    token: creator.token,
  });
  assert.equal(analytics.status, 200, analytics.text);
  assert.equal(analytics.json.data.updatesCount, 1);
  assert.equal(analytics.json.data.milestonesDone, 0);
  assert.equal(analytics.json.data.engagement.favorites, 2);
  assert.equal(analytics.json.data.engagement.seriesFollowers, 2);
  assert.equal(analytics.json.data.engagement.creatorFollowers, 1);
});
