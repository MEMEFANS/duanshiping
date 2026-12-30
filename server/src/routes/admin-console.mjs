import { readFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import { AppError } from '../errors.mjs';

/**
 * The admin console is same-origin static HTML/CSS/JS with no inline script or
 * style. API routes keep the stricter `default-src 'none'` header set in app.mjs.
 */
export const ADMIN_CONSOLE_CSP = [
  "default-src 'self'",
  "script-src 'self'",
  "style-src 'self'",
  "img-src 'self' data:",
  "font-src 'self'",
  "connect-src 'self'",
  "base-uri 'none'",
  "object-src 'none'",
  "frame-ancestors 'none'",
  "form-action 'self'",
].join('; ');

const FILES = new Map([
  ['/admin', { file: 'index.html', type: 'text/html; charset=utf-8' }],
  ['/admin/index.html', { file: 'index.html', type: 'text/html; charset=utf-8' }],
  ['/admin/admin.css', { file: 'admin.css', type: 'text/css; charset=utf-8' }],
  ['/admin/admin.js', { file: 'admin.js', type: 'text/javascript; charset=utf-8' }],
  ['/admin/favicon.svg', { file: 'favicon.svg', type: 'image/svg+xml; charset=utf-8' }],
]);

function assetPath(file) {
  return fileURLToPath(new URL(`../../admin/${file}`, import.meta.url));
}

export function registerAdminConsoleRoutes(router) {
  for (const [routePath, asset] of FILES) {
    router.get(routePath, async (ctx) => {
      let content;
      try {
        content = await readFile(assetPath(asset.file));
      } catch (error) {
        if (error && error.code === 'ENOENT') {
          throw new AppError('ADMIN_ASSET_NOT_FOUND', 404, '管理后台资源不存在');
        }
        throw error;
      }
      ctx.res.statusCode = 200;
      ctx.res.setHeader('Content-Type', asset.type);
      ctx.res.setHeader('Content-Length', content.length);
      ctx.res.setHeader('Content-Security-Policy', ADMIN_CONSOLE_CSP);
      ctx.res.setHeader('Cross-Origin-Resource-Policy', 'same-origin');
      ctx.res.end(content);
      return null;
    });
  }
}
