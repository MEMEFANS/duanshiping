import { optionalAuth, requireAuth, requireComplete } from './helpers.mjs';

export function registerProjectRoutes(router) {
  router.get('/api/v1/projects', (ctx) => {
    return { status: 200, data: ctx.services.projects.listPublicProjects(ctx.query) };
  });

  router.post('/api/v1/projects', (ctx) => {
    const { user } = requireComplete(ctx);
    const project = ctx.services.projects.createProject(user, ctx.body);
    return { status: 201, data: { project } };
  });

  router.get('/api/v1/projects/:slug', (ctx) => {
    const auth = optionalAuth(ctx);
    const project = ctx.services.projects.getPublicProject(ctx.params.slug, auth ? auth.user : null);
    return { status: 200, data: { project } };
  });

  router.patch('/api/v1/projects/:id', (ctx) => {
    const { user } = requireComplete(ctx);
    const project = ctx.services.projects.updateProject(user, ctx.params.id, ctx.body);
    return { status: 200, data: { project } };
  });

  router.post('/api/v1/projects/:id/submit', (ctx) => {
    const { user } = requireComplete(ctx);
    const project = ctx.services.projects.submitProject(user, ctx.params.id);
    return { status: 200, data: { project } };
  });

  router.get('/api/v1/projects/:slug/comments', (ctx) => {
    const auth = optionalAuth(ctx);
    const data = ctx.services.projects.listComments(ctx.params.slug, auth ? auth.user : null);
    return { status: 200, data };
  });

  router.post('/api/v1/projects/:id/comments', (ctx) => {
    const { user } = requireComplete(ctx);
    const data = ctx.services.projects.createComment(user, ctx.params.id, ctx.body);
    return { status: 201, data };
  });

  router.post('/api/v1/comments/:id/like', (ctx) => {
    const { user } = requireComplete(ctx);
    return { status: 200, data: ctx.services.projects.toggleCommentLike(user, ctx.params.id) };
  });

  router.post('/api/v1/comments/:id/replies', (ctx) => {
    const { user } = requireComplete(ctx);
    const data = ctx.services.projects.createReply(user, ctx.params.id, ctx.body);
    return { status: 201, data };
  });

  router.post('/api/v1/projects/:id/support', (ctx) => {
    const { user } = requireComplete(ctx);
    const data = ctx.services.projects.supportProject(user, ctx.params.id, ctx.body);
    return { status: data.duplicate ? 200 : 201, data };
  });

  router.put('/api/v1/projects/:id/favorite', (ctx) => {
    const { user } = requireComplete(ctx);
    return { status: 200, data: ctx.services.social.setFavorite(user, ctx.params.id, true) };
  });

  router.delete('/api/v1/projects/:id/favorite', (ctx) => {
    const { user } = requireComplete(ctx);
    return { status: 200, data: ctx.services.social.setFavorite(user, ctx.params.id, false) };
  });

  router.put('/api/v1/projects/:id/follow-series', (ctx) => {
    const { user } = requireComplete(ctx);
    return { status: 200, data: ctx.services.social.setSeriesFollow(user, ctx.params.id, true) };
  });

  router.delete('/api/v1/projects/:id/follow-series', (ctx) => {
    const { user } = requireComplete(ctx);
    return { status: 200, data: ctx.services.social.setSeriesFollow(user, ctx.params.id, false) };
  });

  router.put('/api/v1/projects/:id/watch-history', (ctx) => {
    const { user } = requireComplete(ctx);
    const entry = ctx.services.social.upsertWatchHistory(user, ctx.params.id, ctx.body);
    return { status: 200, data: { entry } };
  });

  router.post('/api/v1/projects/:id/updates', (ctx) => {
    const { user } = requireComplete(ctx);
    const data = ctx.services.projects.addProjectUpdate(user, ctx.params.id, ctx.body);
    return { status: 201, data };
  });

  router.post('/api/v1/projects/:id/milestones/:milestoneId/toggle', (ctx) => {
    const { user } = requireComplete(ctx);
    const data = ctx.services.projects.toggleMilestone(
      user,
      ctx.params.id,
      ctx.params.milestoneId,
      ctx.body,
    );
    return { status: 200, data };
  });

  router.post('/api/v1/projects/:id/shipping-notices', (ctx) => {
    const { user } = requireComplete(ctx);
    const data = ctx.services.projects.sendShippingNotices(user, ctx.params.id, ctx.body);
    return { status: 200, data };
  });

  router.post('/api/v1/projects/:id/reports', (ctx) => {
    const { user } = requireComplete(ctx);
    const data = ctx.services.projects.createReport(user, ctx.params.id, ctx.body);
    return { status: 201, data };
  });

  router.get('/api/v1/projects/:id/analytics', (ctx) => {
    const { user } = requireAuth(ctx);
    return { status: 200, data: ctx.services.projects.getAnalytics(user, ctx.params.id) };
  });

  router.get('/api/v1/creators/:id', (ctx) => {
    const auth = optionalAuth(ctx);
    const data = ctx.services.projects.getCreatorPage(ctx.params.id, auth ? auth.user : null);
    return { status: 200, data };
  });

  router.put('/api/v1/creators/:id/follow', (ctx) => {
    const { user } = requireComplete(ctx);
    return { status: 200, data: ctx.services.social.setCreatorFollow(user, ctx.params.id, true) };
  });

  router.delete('/api/v1/creators/:id/follow', (ctx) => {
    const { user } = requireComplete(ctx);
    return { status: 200, data: ctx.services.social.setCreatorFollow(user, ctx.params.id, false) };
  });
}
