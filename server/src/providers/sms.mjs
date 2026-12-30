import { AppError, providerNotConfigured } from '../errors.mjs';

/**
 * SMS adapters.
 * - mock: development/test only; never contacts a network and returns devCode.
 * - http/webhook: generic vendor bridge. It is configured only when
 *   SMS_WEBHOOK_URL is present. No specific vendor is claimed or tested.
 */
export function createSmsProvider(config, options = {}) {
  const fetchImpl = options.fetchImpl || globalThis.fetch;

  if (config.smsProvider === 'mock') {
    const allowed = !config.isProduction;
    return {
      name: 'mock',
      kind: 'mock',
      configured: allowed,
      async sendCode({ phone, code, purpose, expiresInSeconds }) {
        if (!allowed) {
          throw providerNotConfigured('sms', '短信 mock 仅允许在非生产环境使用');
        }
        void phone;
        void purpose;
        void expiresInSeconds;
        return { provider: 'mock', delivered: true, devCode: code };
      },
    };
  }

  const webhookUrl = config.smsWebhookUrl;
  return {
    name: 'http',
    kind: 'http',
    configured: Boolean(webhookUrl),
    async sendCode({ phone, code, purpose, expiresInSeconds }) {
      if (!webhookUrl) {
        throw providerNotConfigured(
          'sms',
          'SMS_PROVIDER=http/webhook 需要配置 SMS_WEBHOOK_URL；当前未配置短信网关',
        );
      }
      const headers = { 'content-type': 'application/json' };
      if (config.smsWebhookToken) {
        headers.authorization = `Bearer ${config.smsWebhookToken}`;
      }
      let response;
      try {
        response = await fetchImpl(webhookUrl, {
          method: 'POST',
          headers,
          body: JSON.stringify({ phone, code, purpose, expiresInSeconds }),
          signal: AbortSignal.timeout(10_000),
        });
      } catch {
        throw new AppError('SMS_DELIVERY_FAILED', 502, '短信发送失败，请稍后重试');
      }
      if (!response.ok) {
        throw new AppError('SMS_DELIVERY_FAILED', 502, '短信发送失败，请稍后重试', {
          providerStatus: response.status,
        });
      }
      return { provider: 'http', delivered: true };
    },
  };
}
