import { AppError, providerNotConfigured } from '../errors.mjs';

/**
 * Best-effort Douyin Open Platform OAuth adapter. It is intentionally marked
 * unverified: vendor permissions, scopes and API payloads can change and must
 * be checked against current Douyin documentation before production use.
 */
export function createDouyinProvider(config, options = {}) {
  const fetchImpl = options.fetchImpl || globalThis.fetch;
  const { douyinClientKey: clientKey, douyinClientSecret: clientSecret, douyinRedirectUri: redirectUri } =
    config;
  const configured = Boolean(clientKey && clientSecret && redirectUri);

  function assertConfigured() {
    if (!configured) {
      throw providerNotConfigured(
        'douyin',
        '抖音登录未配置：需要同时设置 DOUYIN_CLIENT_KEY、DOUYIN_CLIENT_SECRET 与 DOUYIN_REDIRECT_URI',
      );
    }
  }

  return {
    name: 'douyin',
    configured,
    buildAuthorizeUrl(state) {
      assertConfigured();
      const query = new URLSearchParams({
        client_key: clientKey,
        response_type: 'code',
        scope: 'user_info',
        redirect_uri: redirectUri,
        state,
      });
      return `https://open.douyin.com/platform/oauth/connect/?${query.toString()}`;
    },

    /** Exchange an authorization code. Numeric `error_code` values are failures. */
    async exchangeCode(code) {
      assertConfigured();
      let response;
      try {
        response = await fetchImpl('https://open.douyin.com/oauth/access_token/', {
          method: 'POST',
          headers: { 'content-type': 'application/x-www-form-urlencoded' },
          body: new URLSearchParams({
            client_key: clientKey,
            client_secret: clientSecret,
            code,
            grant_type: 'authorization_code',
          }),
          signal: AbortSignal.timeout(10_000),
        });
      } catch {
        throw new AppError('OAUTH_PROVIDER_ERROR', 502, '抖音授权服务暂时不可用');
      }
      let payload;
      try {
        payload = await response.json();
      } catch {
        throw new AppError('OAUTH_PROVIDER_ERROR', 502, '抖音授权服务返回了无法解析的响应');
      }
      const data = payload && payload.data;
      if (!response.ok || !data || !data.access_token || !data.open_id) {
        throw new AppError('OAUTH_EXCHANGE_FAILED', 502, '抖音授权码换取令牌失败');
      }
      return {
        accessToken: String(data.access_token),
        openId: String(data.open_id),
        expiresIn: Number(data.expires_in) || null,
        scope: data.scope ? String(data.scope) : null,
      };
    },

    /** Fetch the minimal public profile. Only open_id/nickname/avatar are used. */
    async fetchUser(accessToken, openId) {
      assertConfigured();
      let response;
      try {
        const query = new URLSearchParams({ access_token: accessToken, open_id: openId });
        response = await fetchImpl(`https://open.douyin.com/oauth/userinfo/?${query.toString()}`, {
          method: 'GET',
          signal: AbortSignal.timeout(10_000),
        });
      } catch {
        throw new AppError('OAUTH_PROVIDER_ERROR', 502, '抖音用户信息服务暂时不可用');
      }
      let payload;
      try {
        payload = await response.json();
      } catch {
        throw new AppError('OAUTH_PROVIDER_ERROR', 502, '抖音用户信息服务返回了无法解析的响应');
      }
      const data = payload && payload.data;
      if (!response.ok || !data || (payload.error_code && Number(payload.error_code) !== 0)) {
        throw new AppError('OAUTH_PROVIDER_ERROR', 502, '获取抖音用户信息失败');
      }
      return {
        openId: data.open_id ? String(data.open_id) : openId,
        nickname: typeof data.nickname === 'string' ? data.nickname : '',
        avatar: typeof data.avatar === 'string' ? data.avatar : '',
      };
    },
  };
}
