import { providerNotConfigured } from '../errors.mjs';

/**
 * Push delivery is intentionally not wired into notification writes yet.
 * Notifications are always stored in SQLite. `log` is a development sink only;
 * FCM/APNs/vendor names are reserved but have no delivery adapter.
 */
export function createPushProvider(config) {
  const name = config.pushProvider;
  if (name === 'log' && !config.isProduction) {
    return {
      name: 'log',
      configured: false,
      developmentOnly: true,
      async send({ userId, title, body }) {
        // Deliberately no-op apart from a metadata-only development log.
        console.error(`[push:log] user=${userId} titleChars=${String(title || '').length} bodyChars=${String(body || '').length}`);
        return { provider: 'log', delivered: false, simulated: true };
      },
    };
  }
  if (name === 'none') {
    return {
      name: 'none',
      configured: false,
      async send() {
        return { provider: 'none', delivered: false };
      },
    };
  }
  return {
    name,
    configured: false,
    async send() {
      throw providerNotConfigured(name, `${name} 推送适配器尚未实现（当前仅持久化站内通知）`);
    },
  };
}
