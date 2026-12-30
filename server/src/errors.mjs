export class AppError extends Error {
  constructor(code, status, message, details) {
    super(message);
    this.name = 'AppError';
    this.code = code;
    this.status = status;
    if (details !== undefined) this.details = details;
  }
}

export function validationError(field, message, details = {}) {
  return new AppError('VALIDATION_ERROR', 400, message, { field, ...details });
}

export function notFound(code = 'NOT_FOUND', message = '资源不存在') {
  return new AppError(code, 404, message);
}

export function forbidden(message = '没有权限执行此操作') {
  return new AppError('FORBIDDEN', 403, message);
}
export function conflict(code, message, details) {
  return new AppError(code, 409, message, details);
}

export function providerNotConfigured(provider, message) {
  return new AppError(
    'provider_not_configured',
    503,
    message || `${provider} provider is not configured`,
    { provider },
  );
}
