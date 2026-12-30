export function registerPublicRoutes(router) {
  router.get('/healthz', (ctx) => {
    const check = ctx.db.prepare('SELECT 1 AS ok').get();
    if (!check || Number(check.ok) !== 1) {
      return {
        status: 503,
        data: { status: 'unavailable', database: 'error', time: ctx.services.nowIso() },
      };
    }
    return {
      status: 200,
      data: {
        status: 'ok',
        database: 'ok',
        time: ctx.services.nowIso(),
        version: ctx.services.version,
      },
    };
  });

  router.get('/api/v1/health', (ctx) => {
    const check = ctx.db.prepare('SELECT 1 AS ok').get();
    return {
      status: check ? 200 : 503,
      data: {
        status: check ? 'ok' : 'unavailable',
        database: check ? 'ok' : 'error',
        apiVersion: 'v1',
        time: ctx.services.nowIso(),
      },
    };
  });

  router.get('/api/v1/ops/public', (ctx) => {
    return { status: 200, data: ctx.services.admin.getPublicOps() };
  });
}
