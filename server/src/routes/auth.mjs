import { AppError, providerNotConfigured } from '../errors.mjs';
import { rejectUnknown, stringField } from '../validation.mjs';
import { requireAuth } from './helpers.mjs';

export function registerAuthRoutes(router) {
  router.post('/api/v1/auth/otp/request', async (ctx) => {
    rejectUnknown(ctx.body, ['phone']);
    const phone = stringField(ctx.body, 'phone', { required: true, min: 11, max: 11 });
    const data = await ctx.services.auth.requestOtp({ phone, ip: ctx.ip });
    return { status: 200, data };
  });

  router.post('/api/v1/auth/otp/verify', async (ctx) => {
    rejectUnknown(ctx.body, ['phone', 'code']);
    const phone = stringField(ctx.body, 'phone', { required: true, min: 11, max: 11 });
    const code = stringField(ctx.body, 'code', { required: true, min: 6, max: 6 });
    const data = await ctx.services.auth.verifyOtp({ phone, code, device: ctx.device });
    return { status: 200, data };
  });

  router.get('/api/v1/auth/admin-status', (ctx) => {
    return {
      status: 200,
      data: { adminConfigured: Boolean(ctx.config.adminPhone) },
    };
  });

  router.post('/api/v1/auth/logout', (ctx) => {
    const { session } = requireAuth(ctx);
    return { status: 200, data: ctx.services.auth.logout(session.id) };
  });

  router.post('/api/v1/auth/douyin/start', (ctx) => {
    rejectUnknown(ctx.body || {}, []);
    return { status: 200, data: ctx.services.auth.startDouyin() };
  });

  router.get('/api/v1/auth/douyin/callback', async (ctx) => {
    if (!ctx.services.auth.douyin.configured) {
      throw providerNotConfigured('douyin', '抖音登录尚未配置');
    }
    const error = ctx.query.get('error');
    if (error) {
      throw new AppError('OAUTH_DENIED', 400, '用户取消或拒绝了抖音授权');
    }
    const data = await ctx.services.auth.completeDouyin({
      code: ctx.query.get('code') || '',
      state: ctx.query.get('state') || '',
      device: ctx.device,
    });
    return { status: 200, data };
  });
}
