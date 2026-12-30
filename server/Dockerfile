FROM node:24-bookworm-slim

# Production defaults for the container. Real secrets and ADMIN_PHONE must be
# supplied at runtime (e.g. via docker compose env_file); never bake them in.
ENV NODE_ENV=production \
    HOST=0.0.0.0 \
    PORT=3000 \
    DATABASE_PATH=/app/data/gongmu.sqlite

WORKDIR /app

COPY --chown=node:node package.json ./
COPY --chown=node:node src ./src
COPY --chown=node:node admin ./admin
COPY --chown=node:node scripts ./scripts

RUN mkdir -p /app/data && chown -R node:node /app

USER node
EXPOSE 3000
VOLUME ["/app/data"]

# The application only serves HTTP here; terminate TLS at a reverse proxy.
HEALTHCHECK --interval=30s --timeout=5s --start-period=20s --retries=3 \
  CMD node -e "fetch('http://127.0.0.1:' + (process.env.PORT || 3000) + '/healthz').then(r => { if (!r.ok) process.exit(1); }).catch(() => process.exit(1));"

CMD ["node", "src/server.mjs"]
