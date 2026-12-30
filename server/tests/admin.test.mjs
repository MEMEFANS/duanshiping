import assert from 'node:assert/strict';
import test from 'node:test';
import {
  createAndApprove,
  createProject,
  login,
  loginAdmin,
  startTestServer,
} from './helpers.mjs';

test('admin ops, featured validation/visibility, overview counts and audit-log pagination', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const { request } = app;
  const admin = await loginAdmin(request);
  const creator = await login(request, '13900000061', { nickname: '运营测试创作者' });
  const backer = await login(request, '13900000062', { nickname: '运营测试支持者' });

  const initialOps = await request('GET', '/api/v1/ops/public');
  assert.equal(initialOps.status, 200);
  assert.equal(initialOps.json.data.featuredProject, null);
  assert.ok(initialOps.json.data.announcement.length <= 80);

  const forbiddenAnnouncement = await request('PUT', '/api/v1/admin/ops/announcement', {
    token: creator.token,
    body: { announcement: '普通用户不能修改公告' },
  });
  assert.equal(forbiddenAnnouncement.status, 403);
  const tooLong = await request('PUT', '/api/v1/admin/ops/announcement', {
    token: admin.token,
    body: { announcement: 'x'.repeat(81) },
  });
  assert.equal(tooLong.status, 400);
  const unknownField = await request('PUT', '/api/v1/admin/ops/announcement', {
    token: admin.token,
    body: { announcement: '合法公告', featuredProjectId: 'x' },
  });
  assert.equal(unknownField.status, 400);
  assert.equal(unknownField.json.error.code, 'FIELD_NOT_ALLOWED');
  const newAnnouncement = '测试公告：本周有新片上线。';
  const announcement = await request('PUT', '/api/v1/admin/ops/announcement', {
    token: admin.token,
    body: { announcement: newAnnouncement },
  });
  assert.equal(announcement.status, 200, announcement.text);
  assert.equal(announcement.json.data.announcement, newAnnouncement);
  assert.equal((await request('GET', '/api/v1/ops/public')).json.data.announcement, newAnnouncement);
  const cleared = await request('PUT', '/api/v1/admin/ops/announcement', {
    token: admin.token,
    body: { announcement: '' },
  });
  assert.equal(cleared.json.data.announcement, '');
  assert.equal((await request('GET', '/api/v1/ops/public')).json.data.announcement, '');
  assert.equal(
    (await request('PUT', '/api/v1/admin/ops/announcement', {
      token: admin.token,
      body: { announcement: newAnnouncement },
    })).status,
    200,
  );

  const projectA = await createAndApprove(request, creator.token, admin.token, {
    title: '运营精选项目',
    slug: 'ops-featured-project',
    goal: 3000,
  });
  const projectB = await createAndApprove(request, creator.token, admin.token, {
    title: '运营制作阶段项目',
    slug: 'ops-production-project',
  });
  assert.equal(
    (await request('PATCH', `/api/v1/projects/${projectB.id}`, {
      token: creator.token,
      body: { status: 'production' },
    })).status,
    200,
  );
  const projectC = await createProject(request, creator.token, {
    title: '运营待审核项目',
    slug: 'ops-pending-project',
  });
  assert.equal(projectC.status, 201);

  const invalidMissing = await request('PUT', '/api/v1/admin/ops/featured', {
    token: admin.token,
    body: { projectId: 'prj_missing' },
  });
  assert.equal(invalidMissing.status, 422);
  assert.equal(invalidMissing.json.error.code, 'FEATURED_PROJECT_INVALID');
  const invalidPending = await request('PUT', '/api/v1/admin/ops/featured', {
    token: admin.token,
    body: { projectId: projectC.json.data.project.id },
  });
  assert.equal(invalidPending.status, 422);
  const invalidProduction = await request('PUT', '/api/v1/admin/ops/featured', {
    token: admin.token,
    body: { projectId: projectB.id },
  });
  assert.equal(invalidProduction.status, 422);
  const missingField = await request('PUT', '/api/v1/admin/ops/featured', {
    token: admin.token,
    body: {},
  });
  assert.equal(missingField.status, 400);
  const nonAdminFeatured = await request('PUT', '/api/v1/admin/ops/featured', {
    token: creator.token,
    body: { projectId: projectA.id },
  });
  assert.equal(nonAdminFeatured.status, 403);

  let featured = await request('PUT', '/api/v1/admin/ops/featured', {
    token: admin.token,
    body: { projectId: projectA.id },
  });
  assert.equal(featured.status, 200, featured.text);
  assert.equal(featured.json.data.featuredProjectId, projectA.id);
  assert.equal(featured.json.data.featuredProject.id, projectA.id);
  assert.equal((await request('GET', '/api/v1/ops/public')).json.data.featuredProject.id, projectA.id);

  // Unpublishing hides and clears a featured project; restoring does not re-feature it.
  const unpublish = await request('POST', `/api/v1/admin/projects/${projectA.id}/unpublish`, {
    token: admin.token,
  });
  assert.equal(unpublish.status, 200);
  let ops = await request('GET', '/api/v1/ops/public');
  assert.equal(ops.json.data.featuredProject, null);
  assert.equal(ops.json.data.featuredProjectId, null);
  assert.equal(
    app.db.prepare('SELECT featured_project_id FROM ops_config WHERE id = 1').get().featured_project_id,
    null,
  );
  const restore = await request('POST', `/api/v1/admin/projects/${projectA.id}/restore`, {
    token: admin.token,
  });
  assert.equal(restore.status, 200);
  ops = await request('GET', '/api/v1/ops/public');
  assert.equal(ops.json.data.featuredProject, null);

  featured = await request('PUT', '/api/v1/admin/ops/featured', {
    token: admin.token,
    body: { projectId: projectA.id },
  });
  assert.equal(featured.json.data.featuredProjectId, projectA.id);
  const explicitClear = await request('PUT', '/api/v1/admin/ops/featured', {
    token: admin.token,
    body: { projectId: null },
  });
  assert.equal(explicitClear.status, 200);
  assert.equal(explicitClear.json.data.featuredProject, null);
  assert.equal(explicitClear.json.data.featuredProjectId, null);
  featured = await request('PUT', '/api/v1/admin/ops/featured', {
    token: admin.token,
    body: { projectId: projectA.id },
  });
  assert.equal(featured.json.data.featuredProjectId, projectA.id);

  // Once a project leaves crowdfunding, public ops must not keep featuring it.
  assert.equal(
    (await request('PATCH', `/api/v1/projects/${projectA.id}`, {
      token: creator.token,
      body: { status: 'production' },
    })).status,
    200,
  );
  ops = await request('GET', '/api/v1/ops/public');
  assert.equal(ops.json.data.featuredProject, null);
  assert.equal(ops.json.data.featuredProjectId, null);
  assert.equal(
    (await request('PATCH', `/api/v1/projects/${projectA.id}`, {
      token: creator.token,
      body: { status: 'crowdfunding' },
    })).status,
    200,
  );
  assert.equal(
    (await request('PUT', '/api/v1/admin/ops/featured', {
      token: admin.token,
      body: { projectId: projectA.id },
    })).status,
    200,
  );

  // Create engagement for overview and analytics-like counts.
  const support = await request('POST', `/api/v1/projects/${projectA.id}/support`, {
    token: backer.token,
    body: { tierId: projectA.tiers[0].id, idempotencyKey: 'overview-support-key' },
  });
  assert.equal(support.status, 201, support.text);
  assert.equal(
    (await request('POST', `/api/v1/projects/${projectA.id}/comments`, {
      token: backer.token,
      body: { content: '运营概览测试留言。' },
    })).status,
    201,
  );
  assert.equal(
    (await request('PUT', `/api/v1/projects/${projectA.id}/favorite`, { token: backer.token })).status,
    200,
  );
  assert.equal(
    (await request('PUT', `/api/v1/creators/${creator.user.id}/follow`, { token: backer.token })).status,
    200,
  );
  assert.equal(
    (await request('PUT', `/api/v1/projects/${projectA.id}/follow-series`, { token: backer.token })).status,
    200,
  );
  assert.equal(
    (await request('POST', `/api/v1/projects/${projectA.id}/reports`, {
      token: backer.token,
      body: { reason: '其他', detail: '用于运营概览待处理举报计数。' },
    })).status,
    201,
  );

  const overview = await request('GET', '/api/v1/admin/overview', { token: admin.token });
  assert.equal(overview.status, 200, overview.text);
  const data = overview.json.data;
  assert.equal(data.users.total, 3);
  assert.equal(data.users.active, 3);
  assert.equal(data.users.admins, 1);
  assert.equal(data.users.newLast7Days, 3);
  assert.equal(data.projects.total, 3);
  assert.equal(data.projects.pending, 1);
  assert.equal(data.projects.approved, 2);
  assert.equal(data.projects.rejected, 0);
  assert.equal(data.projects.unpublished, 0);
  assert.equal(data.projects.crowdfunding, 2);
  assert.equal(data.projects.production, 1);
  assert.equal(data.projects.released, 0);
  assert.equal(data.orders.total, 1);
  assert.equal(data.orders.paid, 1);
  assert.equal(data.orders.raised, 50);
  assert.equal(data.engagement.comments, 1);
  assert.equal(data.engagement.favorites, 1);
  assert.equal(data.engagement.follows, 1);
  assert.equal(data.engagement.seriesFollows, 1);
  assert.equal(data.engagement.pendingReports, 1);
  assert.equal(data.engagement.pendingModeration, 0);
  assert.ok(data.engagement.notifications >= 4);

  const adminFiltered = await request(
    'GET',
    '/api/v1/admin/projects?reviewStatus=approved&status=production',
    { token: admin.token },
  );
  assert.equal(adminFiltered.status, 200);
  assert.equal(adminFiltered.json.data.pagination.total, 1);
  assert.equal(adminFiltered.json.data.items[0].id, projectB.id);
  const myProjects = await request('GET', '/api/v1/me/projects', { token: creator.token });
  assert.equal(myProjects.json.data.pagination.total, 3);
  const invalidFilter = await request('GET', '/api/v1/admin/projects?reviewStatus=unknown', {
    token: admin.token,
  });
  assert.equal(invalidFilter.status, 400);

  assert.equal((await request('GET', '/api/v1/admin/audit-logs', { token: creator.token })).status, 403);
  const auditPage = await request('GET', '/api/v1/admin/audit-logs?limit=2&page=1', {
    token: admin.token,
  });
  assert.equal(auditPage.status, 200);
  assert.equal(auditPage.json.data.items.length, 2);
  assert.equal(auditPage.json.data.pagination.limit, 2);
  assert.ok(auditPage.json.data.pagination.total >= 8);
  assert.equal(auditPage.json.data.pagination.hasMore, true);
  const auditAll = await request('GET', '/api/v1/admin/audit-logs?limit=200', { token: admin.token });
  const actions = auditAll.json.data.items.map((item) => item.action);
  for (const action of [
    'ops.announcement.update',
    'ops.featured.update',
    'project.review',
    'project.unpublish',
    'project.restore',
  ]) {
    assert.ok(actions.includes(action), `missing audit action ${action}`);
  }
  const featuredAudit = auditAll.json.data.items.find((item) => item.action === 'ops.featured.update');
  assert.ok(featuredAudit.actorName);
  assert.equal(featuredAudit.actorId, admin.user.id);
  assert.equal(typeof featuredAudit.detail.after, 'string');
  const invalidPage = await request('GET', '/api/v1/admin/audit-logs?limit=201', { token: admin.token });
  assert.equal(invalidPage.status, 400);
});
