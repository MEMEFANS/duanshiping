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

test('review lifecycle: pending hidden, reject, owner edit, resubmit, approve, unpublish and restore', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const { request } = app;
  const admin = await loginAdmin(request);
  const creator = await login(request, '13900000021', { nickname: '创作幕友' });
  const stranger = await login(request, '13900000022', { nickname: '路过幕友' });

  const created = await createProject(request, creator.token);
  assert.equal(created.status, 201, created.text);
  let project = created.json.data.project;
  const projectId = project.id;
  assert.equal(project.reviewStatus, 'pending');
  assert.equal(project.raised, 0);
  assert.equal(project.supporters, 0);
  assert.equal(project.tiers.length, 2);
  assert.equal(project.tiers[0].claimed, 0);
  assert.equal(project.tiers[0].limitCount, 2);
  assert.equal(project.tiers[0].limit, 2);
  assert.equal(project.publishedAt, null);

  const publicBefore = await request('GET', '/api/v1/projects');
  assert.equal(publicBefore.status, 200);
  assert.equal(publicBefore.json.data.pagination.total, 0);
  assert.equal((await request('GET', `/api/v1/projects/${project.slug}`)).status, 404);
  assert.equal((await request('GET', `/api/v1/projects/${project.slug}`, { token: stranger.token })).status, 404);
  assert.equal((await request('GET', `/api/v1/projects/${project.slug}`, { token: creator.token })).status, 200);
  assert.equal((await request('GET', `/api/v1/projects/${project.slug}`, { token: admin.token })).status, 200);

  const mine = await request('GET', '/api/v1/me/projects?reviewStatus=pending', { token: creator.token });
  assert.equal(mine.status, 200);
  assert.equal(mine.json.data.pagination.total, 1);
  assert.equal(mine.json.data.items[0].id, projectId);
  const adminList = await request('GET', '/api/v1/admin/projects?reviewStatus=pending', { token: admin.token });
  assert.equal(adminList.status, 200);
  assert.equal(adminList.json.data.items.some((item) => item.id === projectId), true);

  const nonAdminReview = await request('POST', `/api/v1/admin/projects/${projectId}/review`, {
    token: creator.token,
    body: { approve: true },
  });
  assert.equal(nonAdminReview.status, 403);
  assert.equal(nonAdminReview.json.error.code, 'FORBIDDEN');

  const rejected = await request('POST', `/api/v1/admin/projects/${projectId}/review`, {
    token: admin.token,
    body: { approve: false, note: '请补充主创信息' },
  });
  assert.equal(rejected.status, 200, rejected.text);
  assert.equal(rejected.json.data.project.reviewStatus, 'rejected');
  assert.equal(rejected.json.data.project.reviewNote, '请补充主创信息');
  assert.equal(rejected.json.data.project.publishedAt, null);
  assert.equal((await request('GET', `/api/v1/projects/${project.slug}`)).status, 404);
  assert.equal((await request('GET', '/api/v1/projects')).json.data.pagination.total, 0);
  const rejectedNotifications = await request('GET', '/api/v1/me/notifications', { token: creator.token });
  const rejection = rejectedNotifications.json.data.items.find((item) => item.type === 'REVIEW');
  assert.ok(rejection);
  assert.equal(rejection.title, '项目审核未通过');
  assert.equal(rejection.body, '请补充主创信息');
  assert.equal(rejection.projectId, projectId);
  assert.equal(rejection.read, false);

  // Editing a rejected project keeps it rejected until the explicit resubmit.
  const edited = await request('PATCH', `/api/v1/projects/${projectId}`, {
    token: creator.token,
    body: { title: '修改后的漫剧项目', creatorNote: '已补充主创信息。' },
  });
  assert.equal(edited.status, 200, edited.text);
  assert.equal(edited.json.data.project.reviewStatus, 'rejected');
  assert.equal(edited.json.data.project.reviewNote, '请补充主创信息');
  assert.equal(edited.json.data.project.title, '修改后的漫剧项目');
  assert.equal(edited.json.data.project.creatorNote, '已补充主创信息。');
  assert.equal((await request('GET', `/api/v1/projects/${project.slug}`)).status, 404);

  for (const forbiddenField of [{ raised: 99999 }, { reviewStatus: 'approved' }]) {
    const forbidden = await request('PATCH', `/api/v1/projects/${projectId}`, {
      token: creator.token,
      body: forbiddenField,
    });
    assert.equal(forbidden.status, 400);
    assert.equal(forbidden.json.error.code, 'FIELD_NOT_ALLOWED');
  }

  const strangerSubmit = await request('POST', `/api/v1/projects/${projectId}/submit`, {
    token: stranger.token,
  });
  assert.equal(strangerSubmit.status, 403);
  const submitted = await request('POST', `/api/v1/projects/${projectId}/submit`, { token: creator.token });
  assert.equal(submitted.status, 200, submitted.text);
  assert.equal(submitted.json.data.project.reviewStatus, 'pending');
  assert.equal(submitted.json.data.project.reviewNote, null);
  const secondSubmit = await request('POST', `/api/v1/projects/${projectId}/submit`, { token: creator.token });
  assert.equal(secondSubmit.status, 409);
  assert.equal(secondSubmit.json.error.code, 'PROJECT_NOT_SUBMITTABLE');

  const approved = await request('POST', `/api/v1/admin/projects/${projectId}/review`, {
    token: admin.token,
    body: { approve: true, note: '欢迎上线' },
  });
  assert.equal(approved.status, 200, approved.text);
  project = approved.json.data.project;
  assert.equal(project.reviewStatus, 'approved');
  assert.ok(project.publishedAt);
  const publicAfter = await request('GET', '/api/v1/projects');
  assert.equal(publicAfter.json.data.pagination.total, 1);
  assert.equal(publicAfter.json.data.items[0].id, projectId);
  const anonDetail = await request('GET', `/api/v1/projects/${project.slug}`);
  assert.equal(anonDetail.status, 200);
  assert.equal(anonDetail.json.data.project.reviewNote, '欢迎上线');

  const ownerEdit = await request('PATCH', `/api/v1/projects/${projectId}`, {
    token: creator.token,
    body: { title: '上线后的漫剧项目' },
  });
  assert.equal(ownerEdit.status, 200, ownerEdit.text);
  assert.equal(ownerEdit.json.data.project.reviewStatus, 'approved');
  assert.equal((await request('GET', `/api/v1/projects/${project.slug}`)).json.data.project.title, '上线后的漫剧项目');

  const reviewAgain = await request('POST', `/api/v1/admin/projects/${projectId}/review`, {
    token: admin.token,
    body: { approve: false },
  });
  assert.equal(reviewAgain.status, 409);
  assert.equal(reviewAgain.json.error.code, 'PROJECT_NOT_PENDING');

  const unpublished = await request('POST', `/api/v1/admin/projects/${projectId}/unpublish`, {
    token: admin.token,
    body: { note: '测试下架' },
  });
  assert.equal(unpublished.status, 200, unpublished.text);
  assert.equal(unpublished.json.data.project.reviewStatus, 'unpublished');
  assert.equal(unpublished.json.data.project.reviewNote, '测试下架');
  assert.equal((await request('GET', '/api/v1/projects')).json.data.pagination.total, 0);
  assert.equal((await request('GET', `/api/v1/projects/${project.slug}`)).status, 404);
  assert.equal((await request('GET', `/api/v1/projects/${project.slug}`, { token: creator.token })).status, 200);
  assert.equal((await request('GET', `/api/v1/projects/${project.slug}`, { token: admin.token })).status, 200);
  const submitUnpublished = await request('POST', `/api/v1/projects/${projectId}/submit`, { token: creator.token });
  assert.equal(submitUnpublished.status, 409);

  const restored = await request('POST', `/api/v1/admin/projects/${projectId}/restore`, { token: admin.token });
  assert.equal(restored.status, 200, restored.text);
  assert.equal(restored.json.data.project.reviewStatus, 'approved');
  assert.equal((await request('GET', '/api/v1/projects')).json.data.pagination.total, 1);
  assert.equal((await request('GET', `/api/v1/projects/${project.slug}`)).status, 200);

  const audit = await request('GET', '/api/v1/admin/audit-logs?limit=100', { token: admin.token });
  assert.equal(audit.status, 200);
  const actions = audit.json.data.items.map((item) => item.action);
  assert.ok(actions.includes('project.review'));
  assert.ok(actions.includes('project.resubmit'));
  assert.ok(actions.includes('project.unpublish'));
  assert.ok(actions.includes('project.restore'));
  assert.ok(audit.json.data.items.every((item) => item.actorId === admin.user.id || item.actorId === creator.user.id));
  assert.equal(JSON.stringify(audit.json.data).includes(creator.token), false);
});

test('project creation validation, immutable server fields and unique slugs', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const { request } = app;
  const creator = await login(request, '13900000023', { nickname: '校验幕友' });
  const cases = [
    [{ title: 'A' }, 'title'],
    [{ tagline: '太短' }, 'tagline'],
    [{ synopsis: '太短' }, 'synopsis'],
    [{ goal: 2999 }, 'goal'],
    [{ goal: 5000001 }, 'goal'],
    [{ endAt: new Date(Date.now() - 60_000).toISOString() }, 'endAt'],
    [{ tiers: [] }, 'tiers'],
    [{ tiers: Array.from({ length: 5 }, (_, i) => projectPayload().tiers[0]) }, 'tiers'],
    [{ tiers: [{ ...projectPayload().tiers[0], price: 9 }] }, 'price'],
    [{ tiers: [{ ...projectPayload().tiers[0], limit: 0 }] }, 'limitCount'],
    [{ tiers: [{ ...projectPayload().tiers[0], limit: 1, limitCount: 2 }] }, 'tiers'],
    [{ milestones: Array.from({ length: 13 }, () => projectPayload().milestones[0]) }, 'milestones'],
  ];
  for (const [override, field] of cases) {
    const res = await createProject(request, creator.token, override);
    assert.equal(res.status, 400, JSON.stringify(override));
    assert.equal(res.json.error.code, 'VALIDATION_ERROR');
    assert.equal(res.json.error.details.field, field, JSON.stringify(res.json));
  }
  const reviewField = await createProject(request, creator.token, { reviewStatus: 'approved' });
  assert.equal(reviewField.status, 400);
  assert.equal(reviewField.json.error.code, 'FIELD_NOT_ALLOWED');
  assert.ok(reviewField.json.error.details.fields.includes('reviewStatus'));
  const statusAttempt = await createProject(request, creator.token, { status: 'released' });
  assert.equal(statusAttempt.status, 400);
  assert.equal(statusAttempt.json.error.code, 'VALIDATION_ERROR');

  const first = await createProject(request, creator.token, { slug: 'my-first-project' });
  assert.equal(first.status, 201, first.text);
  assert.equal(first.json.data.project.slug, 'my-first-project');
  assert.equal(first.json.data.project.reviewStatus, 'pending');
  const duplicate = await createProject(request, creator.token, { slug: 'my-first-project' });
  assert.equal(duplicate.status, 409);
  assert.equal(duplicate.json.error.code, 'SLUG_TAKEN');
  const badSlug = await createProject(request, creator.token, { slug: 'Bad Slug!' });
  assert.equal(badSlug.status, 400);
  assert.equal(badSlug.json.error.code, 'VALIDATION_ERROR');
});

test('support flow increments atomically, enforces tier limits and amount, deduplicates orders and notifies buyer', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const { request } = app;
  const admin = await loginAdmin(request);
  const creator = await login(request, '13900000024', { nickname: '众筹发起人' });
  const backer = await login(request, '13900000025', { nickname: '支持者甲' });
  const otherBacker = await login(request, '13900000026', { nickname: '支持者乙' });

  const project = await createAndApprove(request, creator.token, admin.token);
  const tierA = project.tiers[0];
  const tierB = project.tiers[1];
  const id = project.id;

  const pending = await createProject(request, creator.token, {
    tiers: [projectPayload().tiers[1]],
    title: '尚未审核的项目',
  });
  const pendingSupport = await request('POST', `/api/v1/projects/${pending.json.data.project.id}/support`, {
    token: backer.token,
    body: { amount: 50, idempotencyKey: 'pending-key-1' },
  });
  assert.equal(pendingSupport.status, 409);
  assert.equal(pendingSupport.json.error.code, 'PROJECT_NOT_AVAILABLE');
  assert.equal(
    (await request('GET', `/api/v1/projects/${pending.json.data.project.slug}`, { token: creator.token }))
      .json.data.project.raised,
    0,
  );

  const firstBody = {
    tierId: tierA.id,
    amount: 50,
    message: '一起加油',
    anonymous: false,
    idempotencyKey: 'idem-key-1001',
  };
  const first = await request('POST', `/api/v1/projects/${id}/support`, {
    token: backer.token,
    body: firstBody,
  });
  assert.equal(first.status, 201, first.text);
  assert.equal(first.json.data.duplicate, false);
  assert.equal(first.json.data.order.status, 'paid');
  assert.equal(first.json.data.order.amount, 50);
  assert.equal(first.json.data.order.tierId, tierA.id);
  assert.equal(first.json.data.order.tierTitle, tierA.title);
  assert.equal(first.json.data.order.message, '一起加油');
  assert.equal(first.json.data.order.paymentProvider, 'sandbox');
  assert.ok(first.json.data.order.orderNo.startsWith('GM'));
  assert.ok(first.json.data.order.paidAt);

  const duplicate = await request('POST', `/api/v1/projects/${id}/support`, {
    token: backer.token,
    body: firstBody,
  });
  assert.equal(duplicate.status, 200);
  assert.equal(duplicate.json.data.duplicate, true);
  assert.equal(duplicate.json.data.order.id, first.json.data.order.id);
  let detail = (await request('GET', `/api/v1/projects/${project.slug}`)).json.data.project;
  assert.equal(detail.raised, 50);
  assert.equal(detail.supporters, 1);
  assert.equal(detail.tiers[0].claimed, 1);

  const second = await request('POST', `/api/v1/projects/${id}/support`, {
    token: backer.token,
    body: { tierId: tierA.id, idempotencyKey: 'idem-key-1002' },
  });
  assert.equal(second.status, 201, second.text);
  detail = (await request('GET', `/api/v1/projects/${project.slug}`)).json.data.project;
  assert.equal(detail.raised, 100);
  assert.equal(detail.supporters, 2);
  assert.equal(detail.tiers[0].claimed, 2);

  const soldOut = await request('POST', `/api/v1/projects/${id}/support`, {
    token: otherBacker.token,
    body: { tierId: tierA.id, idempotencyKey: 'sold-out-key-1' },
  });
  assert.equal(soldOut.status, 409);
  assert.equal(soldOut.json.error.code, 'TIER_SOLD_OUT');
  detail = (await request('GET', `/api/v1/projects/${project.slug}`)).json.data.project;
  assert.equal(detail.raised, 100);
  assert.equal(detail.supporters, 2);
  assert.equal(detail.tiers[0].claimed, 2);
  assert.equal(Number(app.db.prepare('SELECT COUNT(*) AS c FROM orders WHERE project_id = ?').get(id).c), 2);

  const custom = await request('POST', `/api/v1/projects/${id}/support`, {
    token: otherBacker.token,
    body: { amount: 25, message: '无档位支持', anonymous: true },
  });
  assert.equal(custom.status, 201, custom.text);
  assert.equal(custom.json.data.order.tierId, null);
  assert.equal(custom.json.data.order.tierTitle, '自定义支持');
  assert.equal(custom.json.data.order.anonymous, true);
  detail = (await request('GET', `/api/v1/projects/${project.slug}`)).json.data.project;
  assert.equal(detail.raised, 125);
  assert.equal(detail.supporters, 3);
  assert.equal(detail.tiers[0].claimed, 2);

  const mismatch = await request('POST', `/api/v1/projects/${id}/support`, {
    token: otherBacker.token,
    body: { tierId: tierB.id, amount: 51, idempotencyKey: 'mismatch-key-1' },
  });
  assert.equal(mismatch.status, 400);
  assert.equal(mismatch.json.error.code, 'AMOUNT_MISMATCH');
  const missingAmount = await request('POST', `/api/v1/projects/${id}/support`, {
    token: otherBacker.token,
    body: { tierId: null, idempotencyKey: 'missing-amount-1' },
  });
  assert.equal(missingAmount.status, 400);
  assert.equal(missingAmount.json.error.details.field, 'amount');
  const tooSmall = await request('POST', `/api/v1/projects/${id}/support`, {
    token: otherBacker.token,
    body: { amount: 9, idempotencyKey: 'too-small-key-1' },
  });
  assert.equal(tooSmall.status, 400);
  assert.equal(tooSmall.json.error.details.field, 'amount');
  const foreignTier = await request('POST', `/api/v1/projects/${pending.json.data.project.id}/support`, {
    token: otherBacker.token,
    body: { tierId: tierA.id, idempotencyKey: 'foreign-tier-key' },
  });
  assert.equal(foreignTier.status, 409);
  assert.equal(foreignTier.json.error.code, 'PROJECT_NOT_AVAILABLE');

  const orders = await request('GET', '/api/v1/me/orders', { token: otherBacker.token });
  assert.equal(orders.status, 200);
  assert.equal(orders.json.data.pagination.total, 1);
  assert.equal(orders.json.data.items[0].amount, 25);
  assert.equal(orders.json.data.items[0].project.title, project.title);
  const backerOrders = await request('GET', '/api/v1/me/orders', { token: backer.token });
  assert.equal(backerOrders.json.data.pagination.total, 2);
  assert.equal(backerOrders.json.data.items.some((order) => order.id === duplicate.json.data.order.id), true);

  const notifications = await request('GET', '/api/v1/me/notifications', { token: backer.token });
  assert.equal(notifications.status, 200);
  assert.equal(notifications.json.data.items.filter((item) => item.type === 'SUPPORT').length, 2);
  assert.ok(notifications.json.data.items.every((item) => item.type !== 'SUPPORT' || item.projectId === id));

  // A replay still returns the original order after the campaign has ended.
  app.db.prepare('UPDATE projects SET end_at = ? WHERE id = ?').run(new Date(Date.now() - 1000).toISOString(), id);
  const replayEnded = await request('POST', `/api/v1/projects/${id}/support`, {
    token: backer.token,
    body: firstBody,
  });
  assert.equal(replayEnded.status, 200);
  assert.equal(replayEnded.json.data.order.id, first.json.data.order.id);
  const ended = await request('POST', `/api/v1/projects/${id}/support`, {
    token: backer.token,
    body: { tierId: tierB.id, idempotencyKey: 'ended-key-1' },
  });
  assert.equal(ended.status, 409);
  assert.equal(ended.json.error.code, 'PROJECT_ENDED');
  assert.equal(
    app.db.prepare('SELECT raised, supporters FROM projects WHERE id = ?').get(id).raised,
    125,
  );

  const productionProject = await createAndApprove(request, creator.token, admin.token, {
    title: '制作阶段的项目',
    slug: 'in-production-project',
  });
  const phaseChange = await request('PATCH', `/api/v1/projects/${productionProject.id}`, {
    token: creator.token,
    body: { status: 'production' },
  });
  assert.equal(phaseChange.status, 200, phaseChange.text);
  const notCrowdfunding = await request('POST', `/api/v1/projects/${productionProject.id}/support`, {
    token: backer.token,
    body: { amount: 50, idempotencyKey: 'not-crowdfunding-key' },
  });
  assert.equal(notCrowdfunding.status, 409);
  assert.equal(notCrowdfunding.json.error.code, 'PROJECT_NOT_CROWDFUNDING');
});

test('concurrent support requests cannot oversell a limited tier', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const { request } = app;
  const admin = await loginAdmin(request);
  const creator = await login(request, '13900000027', { nickname: '并发发起人' });
  const backer = await login(request, '13900000028', { nickname: '并发支持者' });
  const project = await createAndApprove(request, creator.token, admin.token, {
    title: '并发名额测试',
    goal: 3000,
    tiers: [
      {
        title: '唯一名额',
        description: '只有一个支持名额。',
        price: 50,
        limitCount: 1,
        estimatedDelivery: '2027-01',
        perks: ['鸣谢'],
      },
    ],
  });
  const responses = await Promise.all(
    Array.from({ length: 6 }, (_, index) =>
      request('POST', `/api/v1/projects/${project.id}/support`, {
        token: backer.token,
        body: { tierId: project.tiers[0].id, idempotencyKey: `race-key-${index}-abcdef` },
      }),
    ),
  );
  assert.deepEqual(responses.map((res) => res.status).sort(), [201, 409, 409, 409, 409, 409]);
  for (const failed of responses.filter((res) => res.status === 409)) {
    assert.equal(failed.json.error.code, 'TIER_SOLD_OUT');
  }
  const detail = (await request('GET', `/api/v1/projects/${project.slug}`)).json.data.project;
  assert.equal(detail.raised, 50);
  assert.equal(detail.supporters, 1);
  assert.equal(detail.tiers[0].claimed, 1);
  assert.equal(Number(app.db.prepare('SELECT COUNT(*) AS c FROM orders WHERE project_id = ?').get(project.id).c), 1);
});

test('owner tier edits preserve claims, block unsafe deletion and add new tiers', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const { request } = app;
  const admin = await loginAdmin(request);
  const creator = await login(request, '13900000037', { nickname: '档位编辑发起人' });
  const backer = await login(request, '13900000038', { nickname: '档位编辑支持者' });
  const project = await createAndApprove(request, creator.token, admin.token, {
    title: '档位编辑测试',
    slug: 'tier-edit-test',
  });
  const [tierA, tierB] = project.tiers;
  for (let i = 0; i < 2; i += 1) {
    const res = await request('POST', `/api/v1/projects/${project.id}/support`, {
      token: backer.token,
      body: { tierId: tierA.id, idempotencyKey: `tier-edit-claim-${i}-abcdef` },
    });
    assert.equal(res.status, 201, res.text);
  }

  const editedTierA = {
    id: tierA.id,
    title: '早鸟升级档',
    description: '已支持者保留原有认领记录。',
    price: 60,
    limitCount: 2,
    estimatedDelivery: '2027-09',
    perks: ['片尾鸣谢', '电子壁纸'],
    popular: true,
  };
  const newTier = {
    title: '新增支持档',
    description: '新增加的第三档支持选项。',
    price: 80,
    limitCount: 5,
    estimatedDelivery: '2027-10',
    perks: ['片尾鸣谢'],
  };
  const edit = await request('PATCH', `/api/v1/projects/${project.id}`, {
    token: creator.token,
    body: { tiers: [editedTierA, newTier] },
  });
  assert.equal(edit.status, 200, edit.text);
  assert.equal(edit.json.data.project.tiers.length, 2);
  const savedA = edit.json.data.project.tiers.find((tier) => tier.id === tierA.id);
  assert.ok(savedA);
  assert.equal(savedA.claimed, 2, 'claimed must be preserved for an existing tier id');
  assert.equal(savedA.title, '早鸟升级档');
  assert.equal(savedA.price, 60);
  assert.equal(savedA.limitCount, 2);
  assert.equal(edit.json.data.project.tiers.some((tier) => tier.id === tierB.id), false);
  const savedNew = edit.json.data.project.tiers.find((tier) => tier.title === '新增支持档');
  assert.ok(savedNew);
  assert.equal(savedNew.claimed, 0);
  assert.equal(Number(savedNew.price), 80);

  const supportNew = await request('POST', `/api/v1/projects/${project.id}/support`, {
    token: backer.token,
    body: { tierId: savedNew.id, idempotencyKey: 'tier-edit-new-tier-support' },
  });
  assert.equal(supportNew.status, 201, supportNew.text);
  assert.equal(supportNew.json.data.order.amount, 80);
  let detail = (await request('GET', `/api/v1/projects/${project.slug}`)).json.data.project;
  assert.equal(detail.raised, 180);
  assert.equal(detail.supporters, 3);
  assert.equal(detail.tiers.find((tier) => tier.id === tierA.id).claimed, 2);

  const lowerThanClaimed = await request('PATCH', `/api/v1/projects/${project.id}`, {
    token: creator.token,
    body: { tiers: [{ ...editedTierA, limitCount: 1 }, { ...newTier, id: savedNew.id, limitCount: 5 }] },
  });
  assert.equal(lowerThanClaimed.status, 409);
  assert.equal(lowerThanClaimed.json.error.code, 'TIER_LIMIT_BELOW_CLAIMED');

  const deleteInUse = await request('PATCH', `/api/v1/projects/${project.id}`, {
    token: creator.token,
    body: { tiers: [{ ...newTier, id: savedNew.id, limitCount: 5 }] },
  });
  assert.equal(deleteInUse.status, 409);
  assert.equal(deleteInUse.json.error.code, 'TIER_IN_USE');
  detail = (await request('GET', `/api/v1/projects/${project.slug}`)).json.data.project;
  assert.equal(detail.tiers.length, 2);
  assert.equal(detail.raised, 180);

  const emptyTiers = await request('PATCH', `/api/v1/projects/${project.id}`, {
    token: creator.token,
    body: { tiers: [] },
  });
  assert.equal(emptyTiers.status, 400);
  assert.equal(emptyTiers.json.error.details.field, 'tiers');
});

test('goal reached flag is returned only on the first crossing order', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const { request } = app;
  const admin = await loginAdmin(request);
  const creator = await login(request, '13900000029', { nickname: '达标发起人' });
  const backer = await login(request, '13900000030', { nickname: '达标支持者' });
  const project = await createAndApprove(request, creator.token, admin.token, {
    title: '目标达成测试',
    goal: 3000,
    tiers: [projectPayload().tiers[1]],
  });
  const crossing = await request('POST', `/api/v1/projects/${project.id}/support`, {
    token: backer.token,
    body: { amount: 3000, idempotencyKey: 'goal-crossing-key-1' },
  });
  assert.equal(crossing.status, 201, crossing.text);
  assert.equal(crossing.json.data.reachedGoal, true);
  const after = await request('POST', `/api/v1/projects/${project.id}/support`, {
    token: backer.token,
    body: { amount: 10, idempotencyKey: 'goal-extra-key-1' },
  });
  assert.equal(after.status, 201, after.text);
  assert.equal(after.json.data.reachedGoal, false);
  const detail = (await request('GET', `/api/v1/projects/${project.slug}`)).json.data.project;
  assert.equal(detail.raised, 3010);
  assert.equal(detail.supporters, 2);
});

test('creator analytics aggregates paid orders, tiers, backers and sample supporters with owner/admin scope', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const { request } = app;
  const admin = await loginAdmin(request);
  const creator = await login(request, '13900000031', { nickname: '数据发起人' });
  const backer = await login(request, '13900000032', { nickname: '数据支持者' });
  const secondBacker = await login(request, '13900000033', { nickname: '数据支持者二号' });
  const outsider = await login(request, '13900000034', { nickname: '无关幕友' });
  const project = await createAndApprove(request, creator.token, admin.token, {
    title: '经营数据测试',
    goal: 3000,
  });
  const [tierA, tierB] = project.tiers;
  const buy = (token, body) =>
    request('POST', `/api/v1/projects/${project.id}/support`, { token, body });
  assert.equal((await buy(backer.token, { tierId: tierA.id, anonymous: true })).status, 201);
  assert.equal((await buy(backer.token, { tierId: tierB.id })).status, 201);
  assert.equal((await buy(backer.token, { amount: 25 })).status, 201);
  assert.equal((await buy(secondBacker.token, { amount: 10 })).status, 201);

  assert.equal(
    (await request('POST', `/api/v1/projects/${project.id}/comments`, {
      token: backer.token,
      body: { content: '期待成片，祝顺利。' },
    })).status,
    201,
  );
  assert.equal(
    (await request('POST', `/api/v1/projects/${project.id}/updates`, {
      token: creator.token,
      body: { title: '首个制作进度', content: '角色设定和第一版分镜已经完成。' },
    })).status,
    201,
  );

  const analytics = await request('GET', `/api/v1/projects/${project.id}/analytics`, { token: creator.token });
  assert.equal(analytics.status, 200, analytics.text);
  const data = analytics.json.data;
  assert.equal(data.projectId, project.id);
  assert.equal(data.raised, 185); // 50 + 100 + 25 + 10
  assert.equal(data.goal, 3000);
  assert.equal(data.supporters, 4);
  assert.equal(data.orderCount, 4);
  assert.equal(data.backerCount, 2);
  assert.equal(data.backers, 2);
  assert.equal(data.perTier.length, 2);
  assert.equal(data.perTier[0].claimed, 1);
  assert.equal(data.perTier[0].revenue, 50);
  assert.equal(data.perTier[1].claimed, 1);
  assert.equal(data.perTier[1].revenue, 100);
  assert.deepEqual(data.customAmount, { orderCount: 2, revenue: 35 });
  assert.equal(data.updatesCount, 1);
  assert.equal(data.commentsCount, 1);
  assert.equal(data.milestonesTotal, 1);
  assert.equal(data.milestonesDone, 0);
  assert.equal(data.engagement.favorites, 0);
  assert.equal(data.sampleSupporters.length, 4);
  const anonymous = data.sampleSupporters.find((item) => item.anonymous);
  assert.ok(anonymous);
  assert.equal(anonymous.userId, null);
  assert.equal(anonymous.displayName, '匿名支持者');
  assert.equal(data.sampleSupporters.some((item) => item.userId === backer.user.id && item.displayName === '数据支持者'), true);

  const byAdmin = await request('GET', `/api/v1/projects/${project.id}/analytics`, { token: admin.token });
  assert.equal(byAdmin.status, 200);
  const forbidden = await request('GET', `/api/v1/projects/${project.id}/analytics`, { token: outsider.token });
  assert.equal(forbidden.status, 403);
  assert.equal(forbidden.json.error.code, 'FORBIDDEN');
  const missing = await request('GET', '/api/v1/projects/prj_missing/analytics', { token: creator.token });
  assert.equal(missing.status, 404);
});

test('public discovery filters by q/genre/status, sorts, paginates and excludes non-approved projects', async (t) => {
  const app = await startTestServer();
  t.after(() => app.close());
  const { request } = app;
  const admin = await loginAdmin(request);
  const creator = await login(request, '13900000035', { nickname: '发现页发起人' });
  const supporter = await login(request, '13900000036', { nickname: '发现页支持者' });
  const first = await createAndApprove(request, creator.token, admin.token, {
    title: '星海旅人',
    tagline: '穿过星海去见你',
    genre: '科幻治愈',
    genres: ['科幻治愈', '奇幻'],
    goal: 3000,
    tiers: [{ ...projectPayload().tiers[1], price: 50 }],
  });
  assert.equal(
    (await request('POST', `/api/v1/projects/${first.id}/support`, {
      token: supporter.token,
      body: { amount: 50 },
    })).status,
    201,
  );
  const second = await createAndApprove(request, creator.token, admin.token, {
    title: '雾城旧事',
    tagline: '雾里藏着一封旧信',
    genre: '古风悬疑',
    genres: ['古风悬疑'],
  });
  assert.equal(
    (await request('PATCH', `/api/v1/projects/${second.id}`, {
      token: creator.token,
      body: { status: 'production' },
    })).status,
    200,
  );
  const pending = await createProject(request, creator.token, {
    title: '猫的午后',
    tagline: '一只橘猫的悠闲午后',
    genre: '都市轻喜',
    genres: ['都市轻喜'],
  });
  assert.equal(pending.status, 201);

  const all = await request('GET', '/api/v1/projects?sort=latest');
  assert.equal(all.status, 200);
  assert.equal(all.json.data.pagination.total, 2);
  assert.deepEqual(new Set(all.json.data.items.map((p) => p.id)), new Set([first.id, second.id]));
  assert.equal(all.json.data.items.some((p) => p.id === pending.json.data.project.id), false);
  assert.ok(all.json.data.items.every((p) => p.reviewStatus === 'approved' && p.creator.id === creator.user.id));

  const search = await request('GET', `/api/v1/projects?q=${encodeURIComponent('星海')}`);
  assert.equal(search.json.data.pagination.total, 1);
  assert.equal(search.json.data.items[0].id, first.id);
  const noSearch = await request('GET', `/api/v1/projects?q=${encodeURIComponent('完全不存在')}`);
  assert.equal(noSearch.json.data.pagination.total, 0);
  const byGenre = await request('GET', `/api/v1/projects?genre=${encodeURIComponent('古风悬疑')}`);
  assert.equal(byGenre.json.data.pagination.total, 1);
  assert.equal(byGenre.json.data.items[0].id, second.id);
  const byStatus = await request('GET', '/api/v1/projects?status=production');
  assert.equal(byStatus.json.data.pagination.total, 1);
  assert.equal(byStatus.json.data.items[0].id, second.id);
  const byCrowdfunding = await request('GET', '/api/v1/projects?status=crowdfunding');
  assert.equal(byCrowdfunding.json.data.pagination.total, 1);
  assert.equal(byCrowdfunding.json.data.items[0].id, first.id);
  const popular = await request('GET', '/api/v1/projects?sort=popular');
  assert.equal(popular.status, 200);
  assert.equal(popular.json.data.items[0].id, first.id);
  const progress = await request('GET', '/api/v1/projects?sort=progress');
  assert.equal(progress.status, 200);
  assert.equal(progress.json.data.items[0].id, first.id);
  const ending = await request('GET', '/api/v1/projects?sort=ending');
  assert.equal(ending.status, 200);
  assert.equal(ending.json.data.items[0].id, first.id);
  const page = await request('GET', '/api/v1/projects?limit=1&page=2');
  assert.equal(page.status, 200);
  assert.equal(page.json.data.items.length, 1);
  assert.equal(page.json.data.pagination.total, 2);
  assert.equal(page.json.data.pagination.totalPages, 2);
  assert.equal(page.json.data.pagination.hasMore, false);
  assert.equal(page.json.data.pagination.page, 2);

  for (const bad of ['sort=unknown', 'status=draft', 'limit=51', 'page=0']) {
    const res = await request('GET', `/api/v1/projects?${bad}`);
    assert.equal(res.status, 400, bad);
    assert.equal(res.json.error.code, 'VALIDATION_ERROR');
  }
});
