import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { DatabaseSync } from 'node:sqlite';
import test from 'node:test';
import { fileURLToPath } from 'node:url';
import { openDatabase } from '../src/db.mjs';
import { seedDemo } from '../src/seed.mjs';

const BACKUP_SCRIPT = fileURLToPath(new URL('../scripts/backup.mjs', import.meta.url));
const RESTORE_SCRIPT = fileURLToPath(new URL('../scripts/restore.mjs', import.meta.url));

function run(script, args) {
  return spawnSync(process.execPath, [script, ...args], {
    encoding: 'utf8',
    timeout: 30_000,
  });
}

function readAnnouncement(dbPath) {
  const db = new DatabaseSync(dbPath, { readOnly: true });
  try {
    return db.prepare('SELECT announcement FROM ops_config WHERE id = 1').get().announcement;
  } finally {
    db.close();
  }
}

function tempDir(t, prefix) {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), prefix));
  t.after(() => fs.rmSync(dir, { recursive: true, force: true }));
  return dir;
}

test('backup captures committed WAL data, validates the snapshot and refuses overwrite without --force', (t) => {
  const dir = tempDir(t, 'gongmu-backup-wal-');
  const source = path.join(dir, 'live.sqlite');
  const destination = path.join(dir, 'snapshot.sqlite');
  const live = openDatabase(source);
  try {
    seedDemo(live);
    const marker = 'WAL-ONLY-MARKER-备份测试';
    live.prepare('UPDATE ops_config SET announcement = ? WHERE id = 1').run(marker);
    assert.ok(fs.existsSync(`${source}-wal`), 'expected an active WAL while the source connection is open');
    assert.ok(fs.statSync(`${source}-wal`).size > 0);

    const first = run(BACKUP_SCRIPT, [source, destination]);
    assert.equal(first.status, 0, first.stderr);
    const firstResult = JSON.parse(first.stdout);
    assert.equal(firstResult.ok, true);
    assert.equal(firstResult.command, 'backup');
    assert.equal(firstResult.integrity, 'ok');
    assert.equal(firstResult.schemaVersion, 2);
    assert.ok(firstResult.bytes > 0);
    // The backup API reads a consistent view including committed WAL frames.
    assert.equal(readAnnouncement(destination), marker);
    const snapshotDb = new DatabaseSync(destination, { readOnly: true });
    try {
      assert.equal(snapshotDb.prepare('SELECT COUNT(*) AS c FROM projects').get().c, 2);
      assert.equal(snapshotDb.prepare('PRAGMA integrity_check').get().integrity_check, 'ok');
    } finally {
      snapshotDb.close();
    }
    const originalSnapshot = fs.readFileSync(destination);

    live.prepare('UPDATE ops_config SET announcement = ? WHERE id = 1').run('NEWER-SOURCE-MARKER');
    const refused = run(BACKUP_SCRIPT, [source, destination]);
    assert.notEqual(refused.status, 0);
    assert.match(refused.stderr, /already exists.*--force/);
    assert.deepEqual(fs.readFileSync(destination), originalSnapshot, 'refused overwrite must leave the backup byte-identical');

    const forced = run(BACKUP_SCRIPT, [source, destination, '--force']);
    assert.equal(forced.status, 0, forced.stderr);
    assert.equal(JSON.parse(forced.stdout).ok, true);
    assert.equal(readAnnouncement(destination), 'NEWER-SOURCE-MARKER');

    const samePath = run(BACKUP_SCRIPT, [source, source, '--force']);
    assert.notEqual(samePath.status, 0);
    assert.match(samePath.stderr, /must be different/);
    const leftovers = fs.readdirSync(dir).filter((name) => name.includes('.tmp'));
    assert.deepEqual(leftovers, []);
  } finally {
    live.close();
  }
});

test('restore validates snapshots, protects non-empty targets and supports explicit replace plus confirmation', (t) => {
  const dir = tempDir(t, 'gongmu-restore-');
  const source = path.join(dir, 'source.sqlite');
  const snapshot = path.join(dir, 'snapshot.sqlite');
  const freshTarget = path.join(dir, 'fresh.sqlite');
  const emptyTarget = path.join(dir, 'empty.sqlite');

  const firstDb = openDatabase(source);
  try {
    seedDemo(firstDb);
    firstDb.prepare('UPDATE ops_config SET announcement = ? WHERE id = 1').run('SNAPSHOT-MARKER');
  } finally {
    firstDb.close();
  }
  const backup = run(BACKUP_SCRIPT, [source, snapshot]);
  assert.equal(backup.status, 0, backup.stderr);

  const laterDb = openDatabase(source);
  try {
    laterDb.prepare('UPDATE ops_config SET announcement = ? WHERE id = 1').run('AFTER-SNAPSHOT');
  } finally {
    laterDb.close();
  }

  const refused = run(RESTORE_SCRIPT, [snapshot, source]);
  assert.notEqual(refused.status, 0);
  assert.match(refused.stderr, /BOTH --replace and --confirm-replace/);
  assert.equal(readAnnouncement(source), 'AFTER-SNAPSHOT');

  const onlyReplace = run(RESTORE_SCRIPT, [snapshot, source, '--replace']);
  assert.notEqual(onlyReplace.status, 0);
  assert.equal(readAnnouncement(source), 'AFTER-SNAPSHOT');
  const onlyConfirm = run(RESTORE_SCRIPT, [snapshot, source, '--confirm-replace']);
  assert.notEqual(onlyConfirm.status, 0);
  assert.match(onlyConfirm.stderr, /requires --replace/);
  assert.equal(readAnnouncement(source), 'AFTER-SNAPSHOT');

  const replaced = run(RESTORE_SCRIPT, [snapshot, source, '--replace', '--confirm-replace']);
  assert.equal(replaced.status, 0, replaced.stderr);
  const replacedResult = JSON.parse(replaced.stdout);
  assert.equal(replacedResult.ok, true);
  assert.equal(replacedResult.command, 'restore');
  assert.equal(replacedResult.replacedExisting, true);
  assert.equal(replacedResult.integrity, 'ok');
  assert.equal(replacedResult.schemaVersion, 2);
  assert.equal(readAnnouncement(source), 'SNAPSHOT-MARKER');
  assert.equal(fs.existsSync(`${source}-wal`), false);
  assert.equal(fs.existsSync(`${source}-shm`), false);

  const toMissing = run(RESTORE_SCRIPT, [snapshot, freshTarget]);
  assert.equal(toMissing.status, 0, toMissing.stderr);
  assert.equal(JSON.parse(toMissing.stdout).replacedExisting, false);
  assert.equal(readAnnouncement(freshTarget), 'SNAPSHOT-MARKER');

  fs.writeFileSync(emptyTarget, '');
  const toEmpty = run(RESTORE_SCRIPT, [snapshot, emptyTarget]);
  assert.equal(toEmpty.status, 0, toEmpty.stderr);
  assert.equal(readAnnouncement(emptyTarget), 'SNAPSHOT-MARKER');

  const samePath = run(RESTORE_SCRIPT, [snapshot, snapshot]);
  assert.notEqual(samePath.status, 0);
  assert.match(samePath.stderr, /must be different/);

  const invalid = path.join(dir, 'not-sqlite.sqlite');
  const invalidTarget = path.join(dir, 'should-not-be-created.sqlite');
  fs.writeFileSync(invalid, 'this is not a SQLite snapshot');
  const invalidRun = run(RESTORE_SCRIPT, [invalid, invalidTarget]);
  assert.notEqual(invalidRun.status, 0);
  assert.equal(fs.existsSync(invalidTarget), false);
  assert.deepEqual(fs.readdirSync(dir).filter((name) => name.includes('.tmp')), []);
  assert.equal(fs.existsSync(`${source}-wal`), false);
});
