import assert from 'node:assert/strict';
import { once } from 'node:events';
import test from 'node:test';
import { createServer } from '../src/app.mjs';
import { loadConfig } from '../src/config.mjs';
import { openDatabase } from '../src/db.mjs';
import { seedDemo } from '../src/seed.mjs';
import { DEFAULT_TEST_ENV, TEST_SECRET } from './helpers.mjs';

test('demo seed is deterministic, idempotent on a non-empty DB and never creates an admin', async (t) => {
  const db = openDatabase(':memory:');
  t.after(() => db.close());
  const first = seedDemo(db);
  assert.equal(first.seeded, true);
  assert.equal(first.projects.length, 2);
  assert.equal(Number(db.prepare('SELECT COUNT(*) AS c FROM users').get().c), 2);
  assert.equal(Number(db.prepare("SELECT COUNT(*) AS c FROM users WHERE role = 'admin'").get().c), 0);
  assert.equal(Number(db.prepare('SELECT COUNT(*) AS c FROM projects').get().c), 2);
  assert.equal(Number(db.prepare('SELECT COUNT(*) AS c FROM project_tiers').get().c), 5);
  const second = seedDemo(db);
  assert.deepEqual(second, { seeded: false, reason: 'database_not_empty' });

  const config = loadConfig(
    { ...DEFAULT_TEST_ENV, DATABASE_PATH: ':memory:', APP_SECRET: TEST_SECRET },
    { loadDotEnv: false },
  );
  const server = createServer({ config, db });
  server.listen(0, '127.0.0.1');
  await once(server, 'listening');
  t.after(async () => {
    const closed = once(server, 'close');
    server.close();
    server.closeIdleConnections();
    await closed;
  });
  const base = `http://127.0.0.1:${server.address().port}`;
  const list = await (await fetch(`${base}/api/v1/projects`)).json();
  assert.equal(list.ok, true);
  assert.equal(list.data.pagination.total, 2);
  assert.ok(list.data.items.every((project) => project.reviewStatus === 'approved'));
  assert.equal(list.data.items.some((project) => project.title === '雾隐长安'), true);
  const ops = await (await fetch(`${base}/api/v1/ops/public`)).json();
  assert.equal(ops.data.featuredProject.slug, 'wu-yin-chang-an');
  const creator = list.data.items.find((project) => project.slug === 'wu-yin-chang-an').creator;
  const homepage = await (await fetch(`${base}/api/v1/creators/${creator.id}`)).json();
  assert.equal(homepage.data.projects.length, 1);
  assert.equal(homepage.data.verified, true);
});
