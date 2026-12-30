import fs from 'node:fs';
import path from 'node:path';
import { pathToFileURL } from 'node:url';
import {
  absolutePath,
  hasNonEmptySidecarData,
  inspectDatabaseFile,
  isSameFile,
  parsePathCommand,
  restrictFilePermissions,
  sidecarPaths,
} from './sqlite-tools.mjs';

const USAGE = `Usage:
  node scripts/restore.mjs <backup-file> <target-db> [--replace --confirm-replace]

Restores a standalone snapshot made by scripts/backup.mjs or by SQLite's online
backup. The backup is integrity-checked before the target is touched.

  * Non-existent or zero-byte, sidecar-free target: no overwrite flags needed.
  * Existing/non-empty target (or any target WAL/SHM sidecar): BOTH
    --replace and --confirm-replace are required. This permanently discards the
    current target contents. Stop the server before restoring.

The backup file must not itself have a non-empty -wal or -journal sidecar.
`;

export function restoreDatabase({ backupFile, target, replace = false, confirmReplace = false }) {
  if (confirmReplace && !replace) {
    throw new Error('--confirm-replace requires --replace');
  }
  const backupPath = absolutePath(backupFile);
  const targetPath = absolutePath(target);
  // Compare the underlying files, not just the strings: hard links, symlinks
  // and case-only aliases on case-insensitive filesystems all name one file.
  if (isSameFile(backupPath, targetPath)) {
    throw new Error('backup and target must be different files');
  }
  if (!fs.existsSync(backupPath) || !fs.statSync(backupPath).isFile()) {
    throw new Error(`backup file not found: ${backupPath}`);
  }
  if (hasNonEmptySidecarData(backupPath)) {
    throw new Error(
      'backup file has a non-empty -wal or -journal sidecar and is not a standalone snapshot; create one with scripts/backup.mjs first',
    );
  }
  const backupInspection = inspectDatabaseFile(backupPath);
  if (!backupInspection.ok) {
    throw new Error(
      `backup failed validation (${backupInspection.integrity}; missing tables: ${backupInspection.missingRequiredTables.join(', ') || 'none'})`,
    );
  }

  if (fs.existsSync(targetPath) && fs.statSync(targetPath).isDirectory()) {
    throw new Error(`restore target is a directory: ${targetPath}`);
  }
  const targetSidecars = sidecarPaths(targetPath).filter((item) => fs.existsSync(item));
  const targetExists = fs.existsSync(targetPath);
  const targetSize = targetExists ? fs.statSync(targetPath).size : 0;
  const needsReplace = targetSidecars.length > 0 || (targetExists && targetSize > 0);
  if (needsReplace && !(replace && confirmReplace)) {
    throw new Error(
      `restore target exists and is not empty (or has SQLite sidecars); pass BOTH --replace and --confirm-replace to discard it: ${targetPath}`,
    );
  }

  fs.mkdirSync(path.dirname(targetPath), { recursive: true });
  // Private sibling temp directory (0700) instead of a predictable file name;
  // the restored database contains account data and must not be world-readable
  // while it is being copied/validated.
  const tempDir = fs.mkdtempSync(
    path.join(path.dirname(targetPath), `.${path.basename(targetPath)}.restore-`),
  );
  const tempPath = path.join(tempDir, 'snapshot.sqlite');
  try {
    fs.copyFileSync(backupPath, tempPath);
    restrictFilePermissions(tempPath);
    const tempInspection = inspectDatabaseFile(tempPath);
    if (!tempInspection.ok) {
      throw new Error(`copied snapshot failed validation: ${tempInspection.integrity}`);
    }
    if (isSameFile(backupPath, targetPath)) {
      throw new Error('backup and target must be different files');
    }
    // Remove the old WAL/SHM/journal BEFORE the standalone snapshot replaces
    // the main file; otherwise SQLite could replay old frames into the restored
    // database on the next open.
    for (const sidecar of sidecarPaths(targetPath)) fs.rmSync(sidecar, { force: true });
    fs.renameSync(tempPath, targetPath);
    const finalInspection = inspectDatabaseFile(targetPath);
    if (!finalInspection.ok) {
      throw new Error(`restored database failed final validation: ${finalInspection.integrity}`);
    }
    return {
      backup: backupPath,
      target: targetPath,
      replacedExisting: needsReplace,
      bytes: fs.statSync(targetPath).size,
      integrity: finalInspection.integrity,
      schemaVersion: finalInspection.schemaVersion,
    };
  } finally {
    // Cleans the partial copy on failure and the empty directory on success.
    fs.rmSync(tempDir, { recursive: true, force: true });
  }
}

const isMain =
  Boolean(process.argv[1]) &&
  import.meta.url === pathToFileURL(path.resolve(process.argv[1])).href;

if (isMain) {
  try {
    const { help, paths, flags } = parsePathCommand(process.argv.slice(2), [
      '--replace',
      '--confirm-replace',
    ]);
    if (help) {
      console.log(USAGE);
    } else {
      const result = restoreDatabase({
        backupFile: paths[0],
        target: paths[1],
        replace: flags.has('--replace'),
        confirmReplace: flags.has('--confirm-replace'),
      });
      console.log(JSON.stringify({ ok: true, command: 'restore', ...result }, null, 2));
    }
  } catch (error) {
    console.error(`restore failed: ${error && error.message ? error.message : error}`);
    console.error(USAGE);
    process.exitCode = 1;
  }
}
