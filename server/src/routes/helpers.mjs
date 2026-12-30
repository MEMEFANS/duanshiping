import { AppError, forbidden } from '../errors.mjs';
import { parseBearerToken } from '../validation.mjs';

export function requireAuth(ctx) {
  if (ctx.auth) return ctx.auth;
  const token = parseBearerToken(ctx.req.headers.authorization);
  if (!token) {
    throw new AppError('UNAUTHENTICATED', 401, '请先登录后再继续');
  }
  ctx.auth = ctx.services.auth.authenticate(token);
  return ctx.auth;
}

/** New users may read and edit /me, but not perform other authenticated writes. */
export function requireComplete(ctx) {
  const auth = requireAuth(ctx);
  if (!Number(auth.user.profile_completed)) {
    throw new AppError('PROFILE_INCOMPLETE', 403, '请先完善昵称等个人资料后再继续', {
      field: 'profile',
    });
  }
  return auth;
}

export function requireAdmin(ctx) {
  const auth = requireAuth(ctx);
  if (auth.user.role !== 'admin') {
    throw forbidden('需要管理员权限');
  }
  return auth;
}

/**
 * Public endpoints are anonymous without an Authorization header. A malformed
 * or expired header is rejected rather than silently downgraded.
 */
export function optionalAuth(ctx) {
  if (ctx.auth) return ctx.auth;
  const header = ctx.req.headers.authorization;
  if (!header) return null;
  const token = parseBearerToken(header);
  if (!token) throw new AppError('UNAUTHENTICATED', 401, '登录状态无效或已过期，请重新登录');
  ctx.auth = ctx.services.auth.authenticate(token);
  return ctx.auth;
}
