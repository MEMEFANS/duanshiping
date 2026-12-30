import { providerNotConfigured } from '../errors.mjs';

/**
 * Payment adapters. Only `sandbox` is implemented and it must never run in
 * production. `wechat` and `alipay` are reserved configuration names only.
 */
export function createPaymentProvider(config) {
  if (config.paymentProvider === 'sandbox') {
    if (config.isProduction) {
      return {
        name: 'sandbox',
        kind: 'sandbox',
        configured: false,
        charge() {
          throw providerNotConfigured('sandbox', 'sandbox 支付禁止用于生产环境');
        },
      };
    }
    return {
      name: 'sandbox',
      kind: 'sandbox',
      configured: true,
      /** Synchronous on purpose: the sandbox never performs real I/O. */
      charge({ orderNo, amount }) {
        return {
          success: true,
          provider: 'sandbox',
          reference: `sandbox_${orderNo}`,
          amount,
          simulated: true,
        };
      },
    };
  }

  const name = config.paymentProvider;
  return {
    name,
    kind: name,
    configured: false,
    charge() {
      throw providerNotConfigured(
        name,
        `${name} 支付适配器尚未实现，请接入对应支付渠道并配置凭证后再启用`,
      );
    },
  };
}

export const createPaymentsProvider = createPaymentProvider;
