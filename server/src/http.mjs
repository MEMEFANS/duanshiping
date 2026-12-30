import { BODY_LIMIT_BYTES } from './constants.mjs';
import { AppError } from './errors.mjs';

function escapeRegExp(value) {
  return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

/** Tiny ordered method/path router. Path parameters are URL-decoded. */
export class Router {
  constructor() {
    this.routes = [];
  }

  add(method, path, handler) {
    const names = [];
    const source = path
      .split('/')
      .map((segment) => {
        if (segment.startsWith(':')) {
          names.push(segment.slice(1));
          return '([^/]+)';
        }
        return escapeRegExp(segment);
      })
      .join('/');
    this.routes.push({
      method: method.toUpperCase(),
      handler,
      regex: new RegExp(`^${source}/?$`),
      names,
    });
    return this;
  }

  get(path, handler) {
    return this.add('GET', path, handler);
  }
  post(path, handler) {
    return this.add('POST', path, handler);
  }
  put(path, handler) {
    return this.add('PUT', path, handler);
  }
  patch(path, handler) {
    return this.add('PATCH', path, handler);
  }
  delete(path, handler) {
    return this.add('DELETE', path, handler);
  }

  match(method, pathname) {
    let pathMatched = false;
    const allowed = new Set();
    for (const route of this.routes) {
      const match = route.regex.exec(pathname);
      if (!match) continue;
      pathMatched = true;
      allowed.add(route.method);
      if (route.method !== method) continue;
      const params = {};
      route.names.forEach((name, index) => {
        try {
          params[name] = decodeURIComponent(match[index + 1]);
        } catch {
          throw new AppError('INVALID_URL', 400, 'URL 路径参数编码不正确');
        }
      });
      return { handler: route.handler, params, allowed: [...allowed] };
    }
    return { handler: null, params: {}, allowed: pathMatched ? [...allowed] : [] };
  }
}

/**
 * Read a bounded JSON object. The whole body is drained before a validation
 * error is returned, which lets Node send a clean 413 response.
 */
export function readJsonBody(req, { limit = BODY_LIMIT_BYTES } = {}) {
  return new Promise((resolve, reject) => {
    let total = 0;
    let tooLarge = false;
    let chunks = [];
    const declared = Number(req.headers['content-length']);
    if (Number.isFinite(declared) && declared > limit) tooLarge = true;

    req.on('data', (chunk) => {
      total += chunk.length;
      if (total > limit) {
        tooLarge = true;
        chunks = [];
      } else if (!tooLarge) {
        chunks.push(chunk);
      }
    });
    req.on('end', () => {
      if (tooLarge) {
        reject(new AppError('PAYLOAD_TOO_LARGE', 413, `请求体不能超过 ${limit} 字节`));
        return;
      }
      if (total === 0) {
        resolve({});
        return;
      }
      const contentType = String(req.headers['content-type'] || '');
      if (!/^application\/json(?:\s*;|$)/i.test(contentType)) {
        reject(
          new AppError('UNSUPPORTED_MEDIA_TYPE', 415, '请求体必须使用 Content-Type: application/json'),
        );
        return;
      }
      let parsed;
      try {
        parsed = JSON.parse(Buffer.concat(chunks).toString('utf8'));
      } catch {
        reject(new AppError('INVALID_JSON', 400, '请求体不是合法的 JSON'));
        return;
      }
      if (parsed === null || typeof parsed !== 'object' || Array.isArray(parsed)) {
        reject(new AppError('INVALID_JSON', 400, '请求体必须是 JSON 对象'));
        return;
      }
      resolve(parsed);
    });
    req.on('error', () => reject(new AppError('INVALID_BODY', 400, '无法读取请求体')));
    req.on('aborted', () => reject(new AppError('INVALID_BODY', 400, '请求已中断')));
  });
}

export function sendJson(res, status, payload, extraHeaders = {}) {
  if (res.writableEnded) return;
  const body = JSON.stringify(payload);
  res.statusCode = status;
  res.setHeader('Content-Type', 'application/json; charset=utf-8');
  res.setHeader('Content-Length', Buffer.byteLength(body));
  for (const [key, value] of Object.entries(extraHeaders)) res.setHeader(key, value);
  res.end(body);
}

export function sendEmpty(res, status, extraHeaders = {}) {
  if (res.writableEnded) return;
  res.statusCode = status;
  for (const [key, value] of Object.entries(extraHeaders)) res.setHeader(key, value);
  res.end();
}
