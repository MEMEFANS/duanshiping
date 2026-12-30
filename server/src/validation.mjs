import { AppError, validationError } from './errors.mjs';

export function isPlainObject(value) {
  return value !== null && typeof value === 'object' && !Array.isArray(value);
}

export function assertObject(value, label = '请求体') {
  if (!isPlainObject(value)) {
    throw new AppError('VALIDATION_ERROR', 400, `${label}必须是 JSON 对象`, { field: 'body' });
  }
  return value;
}

export function hasOwn(obj, key) {
  return Object.prototype.hasOwnProperty.call(obj, key);
}

export function rejectUnknown(obj, allowed) {
  const allowedSet = allowed instanceof Set ? allowed : new Set(allowed);
  const fields = Object.keys(obj).filter((key) => !allowedSet.has(key));
  if (fields.length) {
    throw new AppError('FIELD_NOT_ALLOWED', 400, `不允许提交字段：${fields.join(', ')}`, {
      fields,
    });
  }
}

export function stringField(
  obj,
  key,
  { required = false, min = 0, max = Infinity, defaultValue, pattern, patternMessage } = {},
) {
  if (!hasOwn(obj, key) || obj[key] === undefined) {
    if (required) throw validationError(key, `${key} 为必填项`);
    return defaultValue;
  }
  const value = obj[key];
  if (typeof value !== 'string') throw validationError(key, `${key} 必须是字符串`);
  const clean = value.trim();
  if (clean.length < min || clean.length > max) {
    const range =
      min > 0 && max !== Infinity
        ? `长度需为 ${min}..${max}`
        : min > 0
          ? `至少 ${min} 个字符`
          : `不能超过 ${max} 个字符`;
    throw validationError(key, `${key} ${range}`);
  }
  if (pattern && !pattern.test(clean)) {
    throw validationError(key, patternMessage || `${key} 格式不正确`);
  }
  return clean;
}

export function nullableStringField(obj, key, options = {}) {
  if (!hasOwn(obj, key) || obj[key] === undefined) return options.defaultValue;
  if (obj[key] === null) return null;
  return stringField(obj, key, options);
}

export function integerField(
  obj,
  key,
  { required = false, min = Number.MIN_SAFE_INTEGER, max = Number.MAX_SAFE_INTEGER, defaultValue } = {},
) {
  if (!hasOwn(obj, key) || obj[key] === undefined) {
    if (required) throw validationError(key, `${key} 为必填项`);
    return defaultValue;
  }
  const value = obj[key];
  if (typeof value !== 'number' || !Number.isSafeInteger(value) || value < min || value > max) {
    throw validationError(key, `${key} 必须是 ${min}..${max} 之间的整数`);
  }
  return value;
}

export function booleanField(obj, key, { required = false, defaultValue } = {}) {
  if (!hasOwn(obj, key) || obj[key] === undefined) {
    if (required) throw validationError(key, `${key} 为必填项`);
    return defaultValue;
  }
  if (typeof obj[key] !== 'boolean') throw validationError(key, `${key} 必须是布尔值`);
  return obj[key];
}

export function stringArrayField(
  obj,
  key,
  { required = false, defaultValue = [], minItems = 0, maxItems = 20, minItem = 1, maxItem = 40 } = {},
) {
  if (!hasOwn(obj, key) || obj[key] === undefined) {
    if (required) throw validationError(key, `${key} 为必填项`);
    return defaultValue;
  }
  if (!Array.isArray(obj[key])) throw validationError(key, `${key} 必须是字符串数组`);
  if (obj[key].length < minItems || obj[key].length > maxItems) {
    throw validationError(key, `${key} 需包含 ${minItems}..${maxItems} 项`);
  }
  return obj[key].map((item, index) => {
    if (typeof item !== 'string') throw validationError(key, `${key}[${index}] 必须是字符串`);
    const clean = item.trim();
    if (clean.length < minItem || clean.length > maxItem) {
      throw validationError(key, `${key}[${index}] 长度需为 ${minItem}..${maxItem}`);
    }
    return clean;
  });
}

/** Accept ISO date strings and epoch milliseconds, return an ISO UTC string. */
export function dateField(obj, key, { required = false, defaultValue } = {}) {
  if (!hasOwn(obj, key) || obj[key] === undefined) {
    if (required) throw validationError(key, `${key} 为必填项`);
    return defaultValue;
  }
  const value = obj[key];
  let ms;
  if (typeof value === 'number') ms = value;
  else if (typeof value === 'string' && value.trim()) ms = Date.parse(value);
  else ms = NaN;
  if (!Number.isFinite(ms) || Math.abs(ms) > 8.64e15) {
    throw validationError(key, `${key} 必须是有效的日期时间字符串或毫秒时间戳`);
  }
  return new Date(ms).toISOString();
}

export function enumField(obj, key, allowed, { required = false, defaultValue } = {}) {
  if (!hasOwn(obj, key) || obj[key] === undefined) {
    if (required) throw validationError(key, `${key} 为必填项`);
    return defaultValue;
  }
  if (typeof obj[key] !== 'string' || !allowed.includes(obj[key])) {
    throw validationError(key, `${key} 必须是以下值之一：${allowed.join(', ')}`);
  }
  return obj[key];
}

export function parsePagination(query, { defaultLimit = 20, maxLimit = 50 } = {}) {
  const rawPage = query.get('page');
  const rawLimit = query.get('limit');
  const page = rawPage === null || rawPage === '' ? 1 : Number(rawPage);
  const limit = rawLimit === null || rawLimit === '' ? defaultLimit : Number(rawLimit);
  if (!Number.isSafeInteger(page) || page < 1) throw validationError('page', 'page 必须是正整数');
  if (!Number.isSafeInteger(limit) || limit < 1 || limit > maxLimit) {
    throw validationError('limit', `limit 必须是 1..${maxLimit} 的整数`);
  }
  return { page, limit, offset: (page - 1) * limit };
}

export function pageMeta(page, limit, total) {
  return {
    page,
    limit,
    total,
    totalPages: total === 0 ? 0 : Math.ceil(total / limit),
    hasMore: page * limit < total,
  };
}

export function parseBearerToken(header) {
  if (typeof header !== 'string') return null;
  const match = /^Bearer ([A-Za-z0-9_-]{32,256})$/.exec(header.trim());
  return match ? match[1] : null;
}

export const PHONE_RE = /^1[3-9]\d{9}$/;
