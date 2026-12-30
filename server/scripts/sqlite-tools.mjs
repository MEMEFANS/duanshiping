import fs from 'node:fs';
import path from 'node:path';
import { DatabaseSync } from 'node:sqlite';

export const REQUIRED_TABLES = ['schema_migrations', 'users', 'projects', 'orders'];

export function sidecarPaths(filePath) {
  return [`${filePath}-wal`, `${filePath}-shm`, `${filePath}-journal`];
}

export function hasNonEmptySidecarData(filePath) {
  // Also inspect the resolved path. A symlink named "backup.sqlite" can point
  // at a live database whose "backup.sqlite-wal" therefore does not exist even
  // though the real database has hot WAL frames. Restoring from such a link
  // would silently drop those frames when only the main file is copied.
  const candidates = new Set([filePath]);
  try {
    candidates.add(fs.realpathSync.native(filePath));
  } catch {
    // A missing/unresolvable backup is reported by the validation below.
  }
  for (const candidate of candidates) {
    for (const sidecar of [`${candidate}-wal`, `${candidate}-journal`]) {
      try {
        if (fs.statSync(sidecar).size > 0) return true;
      } catch {
        // Missing sidecar is the normal case for a standalone snapshot.
      }
    }
  }
  return false;
}

/**
 * True when two path spellings ultimately name the same existing file. This
 * catches case-only aliases (Windows/macOS), symlinks and hard links, none of
 * which are detected by comparing path.resolve() strings. A backup or restore
 * that treats such an alias as a second file can delete/replace the live
 * source database while it is still being written by the server.
 */
export function isSameFile(firstPath, secondPath) {
  const first = absolutePath(firstPath);
  const second = absolutePath(secondPath);
  if (first === second) return true;
  let realFirst = null;
  let realSecond = null;
  try {
    realFirst = fs.realpathSync.native(first);
  } catch {
    // Missing files are not the same existing file.
  }
  try {
    realSecond = fs.realpathSync.native(second);
  } catch {
    // Missing files are not the same existing file.
  }
  if (realFirst && realSecond && realFirst === realSecond) return true;
  let statFirst = null;
  let statSecond = null;
  try {
    statFirst = fs.statSync(first);
  } catch {
    // Missing target.
  }
  try {
    statSecond = fs.statSync(second);
  } catch {
    // Missing target.
  }
  if (!statFirst || !statSecond) return false;
  return (
    statFirst.dev === statSecond.dev &&
    statFirst.ino === statSecond.ino &&
    statFirst.ino !== 0
  );
}

/**
 * Best-effort owner-only permissions for files that contain account data and
 * authentication material. Returns false on filesystems without POSIX-style
 * permission bits; callers still get a functioning backup.
 */
export function restrictFilePermissions(filePath) {
  try {
    fs.chmodSync(filePath, 0o600);
    return true;
  } catch (error) {
    if (error && ['ENOSYS', 'EOPNOTSUPP', 'EINVAL', 'EPERM'].includes(error.code)) return false;
    throw error;
  }
}

function inspectionFromDb(db) {
  const integrityRows = db.prepare('PRAGMA integrity_check').all();
  const integrity = integrityRows
    .map((row) => String(Object.values(row)[0]))
    .join('; ');
  const tables = new Set(
    db
      .prepare("SELECT name FROM sqlite_master WHERE type = 'table'")
      .all()
      .map((row) => row.name),
  );
  const missingRequiredTables = REQUIRED_TABLES.filter((name) => !tables.has(name));
  let schemaVersion = null;
  if (tables.has('schema_migrations')) {
    try {
      schemaVersion = Number(
        db.prepare('SELECT COALESCE(MAX(version), 0) AS version FROM schema_migrations').get().version,
      );
    } catch {
      schemaVersion = null;
    }
  }
  return {
    ok: integrity === 'ok' && missingRequiredTables.length === 0,
    integrity,
    missingRequiredTables,
    schemaVersion,
  };
}

/** Inspect an open connection without modifying it. */
export function inspectOpenDatabase(db) {
  return inspectionFromDb(db);
}

/**
 * Open a snapshot file read-only and inspect integrity + expected Gongmu tables.
 * Throws for non-SQLite files; callers turn that into a clear CLI failure.
 */
export function inspectDatabaseFile(filePath) {
  if (!fs.existsSync(filePath) || !fs.statSync(filePath).isFile()) {
    throw new Error(`SQLite file not found: ${filePath}`);
  }
  const db = new DatabaseSync(filePath, { readOnly: true });
  try {
    return inspectionFromDb(db);
  } finally {
    db.close();
  }
}

export function parsePathCommand(argv, allowedFlags) {
  const paths = [];
  const flags = new Set();
  for (const argument of argv) {
    if (argument === '--help' || argument === '-h') return { help: true, paths: [], flags };
    if (argument.startsWith('--')) {
      if (!allowedFlags.includes(argument)) throw new Error(`unknown option: ${argument}`);
      flags.add(argument);
      continue;
    }
    paths.push(argument);
  }
  if (paths.length !== 2) {
    throw new Error('expected exactly two paths: <source-file> <destination-file>');
  }
  return { help: false, paths, flags };
}

export function absolutePath(value) {
  return path.resolve(process.cwd(), value);
}
