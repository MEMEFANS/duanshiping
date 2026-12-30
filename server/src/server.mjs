import path from 'node:path';
import { pathToFileURL } from 'node:url';
import { buildApp, createServer } from './app.mjs';
import { ConfigError, loadConfig } from './config.mjs';

export { buildApp, createServer };

const isMain =
  Boolean(process.argv[1]) &&
  import.meta.url === pathToFileURL(path.resolve(process.argv[1])).href;

if (isMain) {
  let server;
  try {
    const config = loadConfig(process.env);
    server = createServer({ config });
    server.on('error', (error) => {
      console.error(`[gongmu:startup] ${error.code || 'SERVER_ERROR'}: ${error.message}`);
      process.exitCode = 1;
    });
    server.listen(config.port, config.host, () => {
      const address = server.address();
      const shown =
        address && typeof address === 'object'
          ? `${address.address}:${address.port}`
          : `${config.host}:${config.port}`;
      console.log(`[gongmu] API listening on http://${shown} (env=${config.nodeEnv})`);
    });
  } catch (error) {
    if (error instanceof ConfigError) {
      console.error(error.message);
    } else {
      console.error(`[gongmu:startup] ${error && error.message ? error.message : error}`);
    }
    process.exitCode = 1;
  }

  if (server) {
    let closing = false;
    const shutdown = (signal) => {
      if (closing) return;
      closing = true;
      console.log(`[gongmu] ${signal} received, closing HTTP server`);
      const force = setTimeout(() => {
        if (typeof server.closeAllConnections === 'function') server.closeAllConnections();
      }, 10_000);
      force.unref();
      server.close(() => {
        clearTimeout(force);
        process.exitCode = 0;
      });
    };
    process.once('SIGINT', () => shutdown('SIGINT'));
    process.once('SIGTERM', () => shutdown('SIGTERM'));
  }
}
