import fs from 'node:fs';
import path from 'node:path';
import { pathToFileURL } from 'node:url';
import { DatabaseSync, backup } from 'node:sqlite';
import {
  absolutePath,
  inspectDatabaseFile,
  inspectOpenDatabase,
  isSameFile,
  parsePathCommand,
  restrictFilePermissions,
  sidecarPaths,
} from './sqlite-tools.mjs';

const USAGE = `Usage:
  node scripts/backup.mjs <source-db> <destination-file> [--force]

Creates a standalone, transactionally consistent SQLite online-backup snapshot.
Committed data still in the source -wal file is included. The destination is
refused if it already exists unless --force is supplied. Backups are written to
a private temporary directory beside the destination, integrity-checked, then
atomically renamed; source and destination aliases of the same underlying file
(hard link, symlink, or case-only spelling) are refused even with --force.
`;

export async function backupDatabase({ source, destination, force = false }) {
  const sourcePath = absolutePath(source);
  const destinationPath = absolutePath(destination);
  // Path strings miss case-only aliases, symlinks and hard links. Treat any of
  // them as the same file: overwriting --force must never replace the live
  // source database (and its WAL) while the server may still be using it.
  if (isSameFile(sourcePath, destinationPath)) {
    throw new Error('source and destination must be different files');
  }
  if (!fs.existsSync(sourcePath) || !fs.statSync(sourcePath).isFile()) {
    throw new Error(`source database file not found: ${sourcePath}`);
  }
  const destinationExists = fs.existsSync(destinationPath);
  if (destinationExists && fs.statSync(destinationPath).isDirectory()) {
    throw new Error(`backup destination is a directory: ${destinationPath}`);
  }
  const destinationSidecars = sidecarPaths(destinationPath).filter((item) => fs.existsSync(item));
  if ((destinationExists || destinationSidecars.length > 0) && !force) {
    throw new Error(`backup destination already exists; pass --force to overwrite: ${destinationPath}`);
  }

  fs.mkdirSync(path.dirname(destinationPath), { recursive: true });
  // A private temp directory (mode 0700) avoids a predictable sibling filename
  // and keeps the snapshot (which contains account data) away from other local
  // users while it is being written and validated.
  const tempDir = fs.mkdtempSync(
    path.join(path.dirname(destinationPath), `.${path.basename(destinationPath)}.backup-`),
  );
  const tempPath = path.join(tempDir, 'snapshot.sqlite');
  let sourceDb = null;
  try {
    sourceDb = new DatabaseSync(sourcePath);
    const sourceInspection = inspectOpenDatabase(sourceDb);
    if (!sourceInspection.ok) {
      throw new Error(
        `source is not a healthy Gongmu database (${sourceInspection.integrity}; missing: ${sourceInspection.missingRequiredTables.join(', ') || 'none'})`,
      );
    }
    // The SQLite online backup API reads a consistent snapshot, including WAL
    // frames, even while the application continues to write to the source.
    await backup(sourceDb, tempPath);
    sourceDb.close();
    sourceDb = null;
    // A backup of a WAL-mode database inherits WAL mode in its header. Switch
    // the temporary snapshot to rollback-journal mode so the delivered backup
    // is one self-contained file and no -wal/-shm files need to travel with it.
    const snapshotDb = new DatabaseSync(tempPath);
    try {
      snapshotDb.exec('PRAGMA wal_checkpoint(TRUNCATE)');
      snapshotDb.exec('PRAGMA journal_mode = DELETE');
    } finally {
      snapshotDb.close();
    }
    for (const sidecar of sidecarPaths(tempPath)) fs.rmSync(sidecar, { force: true });
    restrictFilePermissions(tempPath);
    const snapshotInspection = inspectDatabaseFile(tempPath);
    if (!snapshotInspection.ok) {
      throw new Error(`backup integrity check failed: ${snapshotInspection.integrity}`);
    }
    if (isSameFile(sourcePath, destinationPath)) {
      throw new Error('source and destination must be different files');
    }
    // Re-check immediately before replacement in case another process created
    // the destination while the snapshot was being written.
    const destinationNowExists = fs.existsSync(destinationPath);
    const sidecarsNow = sidecarPaths(destinationPath).filter((item) => fs.existsSync(item));
    if ((destinationNowExists || sidecarsNow.length > 0) && !force) {
      throw new Error(`backup destination already exists; pass --force to overwrite: ${destinationPath}`);
    }
    if (destinationNowExists) {
      if (fs.statSync(destinationPath).isDirectory()) {
        throw new Error(`backup destination is a directory: ${destinationPath}`);
      }
      fs.rmSync(destinationPath, { force: true });
    }
    // Stale sidecars from a replaced backup must never be replayed against the
    // newly renamed snapshot.
    for (const sidecar of sidecarPaths(destinationPath)) fs.rmSync(sidecar, { force: true });
    fs.renameSync(tempPath, destinationPath);
    return {
      source: sourcePath,
      destination: destinationPath,
      bytes: fs.statSync(destinationPath).size,
      integrity: snapshotInspection.integrity,
      schemaVersion: snapshotInspection.schemaVersion,
      includedWal: (() => {
        try {
          return fs.statSync(`${sourcePath}-wal`).size > 0;
        } catch {
          return false;
        }
      })(),
    };
  } catch (error) {
    if (sourceDb) {
      try {
        sourceDb.close();
      } catch {
        // Preserve the original backup error.
      }
    }
    throw error;
  } finally {
    // The snapshot has been renamed out of the temp directory on success; on
    // failure this removes the partial snapshot and any SQLite sidecars.
    fs.rmSync(tempDir, { recursive: true, force: true });
  }
}

const isMain =
  Boolean(process.argv[1]) &&
  import.meta.url === pathToFileURL(path.resolve(process.argv[1])).href;

if (isMain) {
  try {
    const { help, paths, flags } = parsePathCommand(process.argv.slice(2), ['--force']);
    if (help) {
      console.log(USAGE);
    } else {
      const result = await backupDatabase({
        source: paths[0],
        destination: paths[1],
        force: flags.has('--force'),
      });
      console.log(JSON.stringify({ ok: true, command: 'backup', ...result }, null, 2));
    }
  } catch (error) {
    console.error(`backup failed: ${error && error.message ? error.message : error}`);
    console.error(USAGE);
    process.exitCode = 1;
  }
}
