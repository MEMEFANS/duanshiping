import { parsePagination, pageMeta } from '../validation.mjs';
import { requireAdmin } from './helpers.mjs';

export function registerAdminRoutes(router) {
  router.get('/api/v1/admin/projects', (ctx) => {
    requireAdmin(ctx);
    return { status: 200, data: ctx.services.projects.listAdminProjects(ctx.query) };
  });

  router.post('/api/v1/admin/projects/:id/review', (ctx) => {
    const { user } = requireAdmin(ctx);
    const project = ctx.services.admin.reviewProject(user, ctx.params.id, ctx.body);
    return { status: 200, data: { project } };
  });

  router.post('/api/v1/admin/projects/:id/unpublish', (ctx) => {
    const { user } = requireAdmin(ctx);
    const project = ctx.services.admin.unpublishProject(user, ctx.params.id, ctx.body);
    return { status: 200, data: { project } };
  });

  router.post('/api/v1/admin/projects/:id/restore', (ctx) => {
    const { user } = requireAdmin(ctx);
    const project = ctx.services.admin.restoreProject(user, ctx.params.id);
    return { status: 200, data: { project } };
  });

  router.get('/api/v1/admin/reports', (ctx) => {
    requireAdmin(ctx);
    return { status: 200, data: ctx.services.admin.listReports(ctx.query) };
  });

  router.post('/api/v1/admin/reports/:id/resolve', (ctx) => {
    const { user } = requireAdmin(ctx);
    const report = ctx.services.admin.resolveReport(user, ctx.params.id, ctx.body);
    return { status: 200, data: { report } };
  });

  router.get('/api/v1/admin/overview', (ctx) => {
    requireAdmin(ctx);
    return { status: 200, data: ctx.services.admin.overview() };
  });

  router.get('/api/v1/admin/users', (ctx) => {
    requireAdmin(ctx);
    return { status: 200, data: ctx.services.admin.listUsers(ctx.query) };
  });

  router.post('/api/v1/admin/users/:id/status', (ctx) => {
    const { user } = requireAdmin(ctx);
    const data = ctx.services.admin.setUserStatus(user, ctx.params.id, ctx.body);
    return { status: 200, data };
  });

  router.put('/api/v1/admin/ops/announcement', (ctx) => {
    const { user } = requireAdmin(ctx);
    return { status: 200, data: ctx.services.admin.setAnnouncement(user, ctx.body) };
  });

  router.put('/api/v1/admin/ops/featured', (ctx) => {
    const { user } = requireAdmin(ctx);
    return { status: 200, data: ctx.services.admin.setFeatured(user, ctx.body) };
  });

  router.get('/api/v1/admin/audit-logs', (ctx) => {
    requireAdmin(ctx);
    const { page, limit, offset } = parsePagination(ctx.query, { defaultLimit: 50, maxLimit: 200 });
    const { items, total } = ctx.services.audit.list({ page, limit, offset });
    return { status: 200, data: { items, pagination: pageMeta(page, limit, total) } };
  });

  router.get('/api/v1/admin/moderation', (ctx) => {
    requireAdmin(ctx);
    return { status: 200, data: ctx.services.admin.listModeration(ctx.query) };
  });

  router.post('/api/v1/admin/moderation/:id/resolve', (ctx) => {
    const { user } = requireAdmin(ctx);
    const item = ctx.services.admin.resolveModeration(user, ctx.params.id, ctx.body);
    return { status: 200, data: { item } };
  });
}
