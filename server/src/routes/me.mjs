import { serializeSelfUser } from '../serializers.mjs';
import { assertObject, rejectUnknown, stringField } from '../validation.mjs';
import { requireAuth, requireComplete } from './helpers.mjs';

export function registerMeRoutes(router) {
  router.get('/api/v1/me', (ctx) => {
    const { user } = requireAuth(ctx);
    return {
      status: 200,
      data: { user: serializeSelfUser(user), needsProfile: !Number(user.profile_completed) },
    };
  });

  function updateMe(ctx) {
    const { user } = requireAuth(ctx);
    assertObject(ctx.body);
    const updated = ctx.services.accounts.updateMe(user.id, ctx.body);
    return {
      status: 200,
      data: { user: updated, needsProfile: !updated.profileCompleted },
    };
  }
  router.patch('/api/v1/me', updateMe);
  // HttpURLConnection on some Android/JVM stacks rejects PATCH; expose a POST alias.
  router.post('/api/v1/me', updateMe);

  router.get('/api/v1/me/export', (ctx) => {
    const { user } = requireAuth(ctx);
    ctx.res.setHeader('Content-Disposition', 'attachment; filename="gongmu-export.json"');
    return { status: 200, data: ctx.services.accountLifecycle.exportUserData(user.id) };
  });

  router.post('/api/v1/me/deletion/request', async (ctx) => {
    const { user } = requireAuth(ctx);
    rejectUnknown(ctx.body || {}, []);
    const data = await ctx.services.accountLifecycle.requestDeletion(user, ctx.ip);
    return { status: 200, data };
  });

  router.post('/api/v1/me/deletion/confirm', (ctx) => {
    const { user } = requireAuth(ctx);
    rejectUnknown(ctx.body, ['code']);
    const code = stringField(ctx.body, 'code', { required: true, min: 6, max: 6 });
    const data = ctx.services.accountLifecycle.confirmDeletion(user.id, code);
    return { status: 200, data };
  });

  router.get('/api/v1/me/sessions', (ctx) => {
    const { user, session } = requireAuth(ctx);
    return { status: 200, data: ctx.services.auth.listSessions(user.id, session.id) };
  });

  router.delete('/api/v1/me/sessions/:id', (ctx) => {
    const { user } = requireAuth(ctx);
    return { status: 200, data: ctx.services.auth.revokeSession(user.id, ctx.params.id) };
  });

  router.patch('/api/v1/me/creator-profile', (ctx) => {
    const { user } = requireComplete(ctx);
    assertObject(ctx.body);
    const profile = ctx.services.accounts.updateCreatorProfile(user.id, ctx.body);
    return { status: 200, data: { creatorProfile: profile } };
  });

  router.get('/api/v1/me/projects', (ctx) => {
    const { user } = requireAuth(ctx);
    return { status: 200, data: ctx.services.projects.listMyProjects(user.id, ctx.query) };
  });

  router.get('/api/v1/me/orders', (ctx) => {
    const { user } = requireAuth(ctx);
    return { status: 200, data: ctx.services.projects.listMyOrders(user.id, ctx.query) };
  });

  router.get('/api/v1/me/favorites', (ctx) => {
    const { user } = requireAuth(ctx);
    return { status: 200, data: ctx.services.social.listFavorites(user.id) };
  });

  router.get('/api/v1/me/following/creators', (ctx) => {
    const { user } = requireAuth(ctx);
    return { status: 200, data: ctx.services.social.listFollowingCreators(user.id) };
  });

  router.get('/api/v1/me/following/series', (ctx) => {
    const { user } = requireAuth(ctx);
    return { status: 200, data: ctx.services.social.listFollowingSeries(user.id) };
  });

  router.get('/api/v1/me/watch-history', (ctx) => {
    const { user } = requireAuth(ctx);
    return { status: 200, data: ctx.services.social.listWatchHistory(user.id) };
  });

  router.get('/api/v1/me/notifications', (ctx) => {
    const { user } = requireAuth(ctx);
    return { status: 200, data: ctx.services.notifications.list(user.id) };
  });

  router.post('/api/v1/me/notifications/:id/read', (ctx) => {
    const { user } = requireComplete(ctx);
    const notification = ctx.services.notifications.markRead(user.id, ctx.params.id);
    return { status: 200, data: { notification } };
  });

  router.post('/api/v1/me/notifications/read-all', (ctx) => {
    const { user } = requireComplete(ctx);
    return { status: 200, data: ctx.services.notifications.markAllRead(user.id) };
  });
}
