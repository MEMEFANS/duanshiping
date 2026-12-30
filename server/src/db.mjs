import fs from 'node:fs';
import path from 'node:path';
import { DatabaseSync } from 'node:sqlite';
import { DEFAULT_ANNOUNCEMENT } from './constants.mjs';

const INITIAL_SCHEMA = `
CREATE TABLE users (
  id TEXT PRIMARY KEY,
  phone TEXT UNIQUE,
  nickname TEXT NOT NULL CHECK (length(nickname) BETWEEN 2 AND 16),
  handle TEXT,
  avatar_color TEXT NOT NULL DEFAULT '#F25A36'
    CHECK (avatar_color IN ('#F25A36','#D8A44B','#2E9B8F','#4A78C2','#8A6FD1','#6F9B6A')),
  bio TEXT NOT NULL DEFAULT '' CHECK (length(bio) <= 120),
  role TEXT NOT NULL DEFAULT 'user' CHECK (role IN ('user','admin')),
  status TEXT NOT NULL DEFAULT 'active' CHECK (status IN ('active','disabled')),
  phone_verified_at TEXT,
  profile_completed INTEGER NOT NULL DEFAULT 0 CHECK (profile_completed IN (0,1)),
  created_at TEXT NOT NULL,
  updated_at TEXT NOT NULL
);
CREATE UNIQUE INDEX users_handle_unique_ci ON users(lower(handle)) WHERE handle IS NOT NULL;
CREATE INDEX users_role_idx ON users(role);

CREATE TABLE creator_profiles (
  user_id TEXT PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
  studio TEXT NOT NULL DEFAULT '' CHECK (length(studio) <= 40),
  specialty TEXT NOT NULL DEFAULT '' CHECK (length(specialty) <= 24),
  verified INTEGER NOT NULL DEFAULT 0 CHECK (verified IN (0,1)),
  followers_count INTEGER NOT NULL DEFAULT 0 CHECK (followers_count >= 0),
  completed_count INTEGER NOT NULL DEFAULT 0 CHECK (completed_count >= 0),
  updated_at TEXT NOT NULL
);

CREATE TABLE otp_codes (
  id TEXT PRIMARY KEY,
  phone TEXT NOT NULL,
  code_hash TEXT NOT NULL,
  expires_at TEXT NOT NULL,
  attempts INTEGER NOT NULL DEFAULT 0 CHECK (attempts >= 0),
  consumed_at TEXT,
  created_at TEXT NOT NULL,
  purpose TEXT NOT NULL DEFAULT 'login',
  request_ip TEXT NOT NULL DEFAULT ''
);
CREATE INDEX otp_codes_phone_purpose_idx ON otp_codes(phone, purpose, created_at DESC);
CREATE INDEX otp_codes_expires_idx ON otp_codes(expires_at);

CREATE TABLE otp_rate_events (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  phone TEXT NOT NULL,
  ip TEXT NOT NULL,
  created_at TEXT NOT NULL
);
CREATE INDEX otp_rate_phone_idx ON otp_rate_events(phone, created_at);
CREATE INDEX otp_rate_ip_idx ON otp_rate_events(ip, created_at);

CREATE TABLE sessions (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  token_hash TEXT NOT NULL UNIQUE,
  expires_at TEXT NOT NULL,
  revoked_at TEXT,
  created_at TEXT NOT NULL,
  last_seen_at TEXT NOT NULL,
  device TEXT NOT NULL DEFAULT ''
);
CREATE INDEX sessions_user_idx ON sessions(user_id, created_at DESC);

CREATE TABLE oauth_accounts (
  provider TEXT NOT NULL,
  provider_user_id TEXT NOT NULL,
  user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  created_at TEXT NOT NULL,
  PRIMARY KEY (provider, provider_user_id)
);
CREATE INDEX oauth_accounts_user_idx ON oauth_accounts(user_id);

CREATE TABLE oauth_states (
  state_hash TEXT PRIMARY KEY,
  provider TEXT NOT NULL,
  redirect_uri TEXT NOT NULL,
  expires_at TEXT NOT NULL,
  used_at TEXT,
  created_at TEXT NOT NULL
);
CREATE INDEX oauth_states_expires_idx ON oauth_states(expires_at);

CREATE TABLE projects (
  id TEXT PRIMARY KEY,
  slug TEXT NOT NULL UNIQUE,
  creator_id TEXT NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
  title TEXT NOT NULL CHECK (length(title) BETWEEN 2 AND 24),
  tagline TEXT NOT NULL CHECK (length(tagline) BETWEEN 6 AND 36),
  synopsis TEXT NOT NULL CHECK (length(synopsis) BETWEEN 30 AND 1200),
  genre TEXT NOT NULL,
  genres_json TEXT NOT NULL DEFAULT '[]',
  cover TEXT NOT NULL,
  goal INTEGER NOT NULL CHECK (goal BETWEEN 3000 AND 5000000),
  raised INTEGER NOT NULL DEFAULT 0 CHECK (raised >= 0),
  supporters INTEGER NOT NULL DEFAULT 0 CHECK (supporters >= 0),
  end_at TEXT NOT NULL,
  status TEXT NOT NULL DEFAULT 'crowdfunding'
    CHECK (status IN ('crowdfunding','production','released')),
  review_status TEXT NOT NULL DEFAULT 'pending'
    CHECK (review_status IN ('pending','approved','rejected','unpublished')),
  review_note TEXT,
  episode_count INTEGER NOT NULL DEFAULT 6 CHECK (episode_count BETWEEN 1 AND 100),
  duration TEXT NOT NULL,
  tools_json TEXT NOT NULL DEFAULT '[]',
  creator_note TEXT NOT NULL DEFAULT '',
  highlights_json TEXT NOT NULL DEFAULT '[]',
  milestones_json TEXT NOT NULL DEFAULT '[]',
  updates_json TEXT NOT NULL DEFAULT '[]',
  created_at TEXT NOT NULL,
  updated_at TEXT NOT NULL,
  published_at TEXT,
  deleted_at TEXT
);
CREATE INDEX projects_creator_idx ON projects(creator_id, created_at DESC);
CREATE INDEX projects_public_idx ON projects(review_status, status, created_at DESC);
CREATE INDEX projects_end_at_idx ON projects(end_at);
CREATE INDEX projects_created_idx ON projects(created_at DESC);

CREATE TABLE project_tiers (
  id TEXT PRIMARY KEY,
  project_id TEXT NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
  title TEXT NOT NULL CHECK (length(title) BETWEEN 2 AND 24),
  description TEXT NOT NULL CHECK (length(description) BETWEEN 2 AND 200),
  price INTEGER NOT NULL CHECK (price BETWEEN 10 AND 200000),
  limit_count INTEGER CHECK (limit_count IS NULL OR limit_count >= 1),
  claimed INTEGER NOT NULL DEFAULT 0 CHECK (claimed >= 0),
  estimated_delivery TEXT NOT NULL,
  perks_json TEXT NOT NULL DEFAULT '[]',
  popular INTEGER NOT NULL DEFAULT 0 CHECK (popular IN (0,1)),
  sort_order INTEGER NOT NULL DEFAULT 0 CHECK (sort_order >= 0),
  created_at TEXT NOT NULL,
  updated_at TEXT NOT NULL,
  CHECK (limit_count IS NULL OR claimed <= limit_count)
);
CREATE INDEX project_tiers_project_idx ON project_tiers(project_id, sort_order, id);

CREATE TABLE orders (
  id TEXT PRIMARY KEY,
  order_no TEXT NOT NULL UNIQUE,
  user_id TEXT NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
  project_id TEXT NOT NULL REFERENCES projects(id) ON DELETE RESTRICT,
  tier_id TEXT REFERENCES project_tiers(id) ON DELETE SET NULL,
  tier_title TEXT NOT NULL,
  amount INTEGER NOT NULL CHECK (amount BETWEEN 10 AND 200000),
  message TEXT,
  anonymous INTEGER NOT NULL DEFAULT 0 CHECK (anonymous IN (0,1)),
  status TEXT NOT NULL DEFAULT 'paid' CHECK (status IN ('paid','pending','refunded','cancelled')),
  estimated_delivery TEXT,
  perks_json TEXT NOT NULL DEFAULT '[]',
  idempotency_key TEXT,
  created_at TEXT NOT NULL,
  paid_at TEXT,
  payment_provider TEXT NOT NULL DEFAULT 'sandbox',
  payment_ref TEXT
);
CREATE UNIQUE INDEX orders_user_idempotency_unique
  ON orders(user_id, idempotency_key) WHERE idempotency_key IS NOT NULL;
CREATE INDEX orders_user_idx ON orders(user_id, created_at DESC);
CREATE INDEX orders_project_idx ON orders(project_id, created_at DESC);
CREATE INDEX orders_tier_idx ON orders(tier_id);

CREATE TABLE favorites (
  user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  project_id TEXT NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
  created_at TEXT NOT NULL,
  PRIMARY KEY (user_id, project_id)
);
CREATE INDEX favorites_project_idx ON favorites(project_id);

CREATE TABLE follows (
  user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  creator_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  created_at TEXT NOT NULL,
  PRIMARY KEY (user_id, creator_id),
  CHECK (user_id <> creator_id)
);
CREATE INDEX follows_creator_idx ON follows(creator_id);

CREATE TABLE series_follows (
  user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  project_id TEXT NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
  created_at TEXT NOT NULL,
  PRIMARY KEY (user_id, project_id)
);
CREATE INDEX series_follows_project_idx ON series_follows(project_id);

CREATE TABLE watch_history (
  user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  project_id TEXT NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
  clip_key TEXT NOT NULL CHECK (length(clip_key) BETWEEN 1 AND 80),
  position_ms INTEGER NOT NULL DEFAULT 0 CHECK (position_ms BETWEEN 0 AND 86400000),
  updated_at TEXT NOT NULL,
  PRIMARY KEY (user_id, project_id, clip_key)
);
CREATE INDEX watch_history_user_updated_idx ON watch_history(user_id, updated_at DESC);

CREATE TABLE comments (
  id TEXT PRIMARY KEY,
  project_id TEXT NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
  user_id TEXT NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
  content TEXT NOT NULL CHECK (length(content) BETWEEN 2 AND 280),
  created_at TEXT NOT NULL,
  deleted_at TEXT
);
CREATE INDEX comments_project_idx ON comments(project_id, created_at DESC);
CREATE INDEX comments_user_idx ON comments(user_id);

CREATE TABLE comment_likes (
  comment_id TEXT NOT NULL REFERENCES comments(id) ON DELETE CASCADE,
  user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  created_at TEXT NOT NULL,
  PRIMARY KEY (comment_id, user_id)
);
CREATE INDEX comment_likes_user_idx ON comment_likes(user_id);

CREATE TABLE replies (
  id TEXT PRIMARY KEY,
  parent_comment_id TEXT NOT NULL REFERENCES comments(id) ON DELETE CASCADE,
  project_id TEXT NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
  user_id TEXT NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
  content TEXT NOT NULL CHECK (length(content) BETWEEN 2 AND 280),
  created_at TEXT NOT NULL,
  deleted_at TEXT
);
CREATE INDEX replies_parent_idx ON replies(parent_comment_id, created_at ASC);
CREATE INDEX replies_project_idx ON replies(project_id);

CREATE TABLE notifications (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  type TEXT NOT NULL,
  title TEXT NOT NULL,
  body TEXT NOT NULL,
  created_at TEXT NOT NULL,
  read_at TEXT,
  project_id TEXT REFERENCES projects(id) ON DELETE SET NULL
);
CREATE INDEX notifications_user_created_idx ON notifications(user_id, created_at DESC);
CREATE INDEX notifications_user_unread_idx ON notifications(user_id, read_at);

CREATE TABLE reports (
  id TEXT PRIMARY KEY,
  project_id TEXT NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
  reporter_id TEXT REFERENCES users(id) ON DELETE SET NULL,
  reason TEXT NOT NULL CHECK (length(reason) BETWEEN 1 AND 24),
  detail TEXT NOT NULL DEFAULT '' CHECK (length(detail) <= 200),
  status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending','resolved','dismissed')),
  created_at TEXT NOT NULL,
  handled_by TEXT REFERENCES users(id) ON DELETE SET NULL,
  handled_at TEXT
);
CREATE INDEX reports_status_idx ON reports(status, created_at DESC);
CREATE INDEX reports_project_idx ON reports(project_id);

CREATE TABLE ops_config (
  id INTEGER PRIMARY KEY CHECK (id = 1),
  announcement TEXT NOT NULL DEFAULT '' CHECK (length(announcement) <= 80),
  featured_project_id TEXT REFERENCES projects(id) ON DELETE SET NULL,
  updated_at TEXT NOT NULL
);

CREATE TABLE audit_logs (
  id TEXT PRIMARY KEY,
  actor_id TEXT REFERENCES users(id) ON DELETE SET NULL,
  action TEXT NOT NULL,
  entity_type TEXT NOT NULL,
  entity_id TEXT,
  detail_json TEXT NOT NULL DEFAULT '{}',
  created_at TEXT NOT NULL
);
CREATE INDEX audit_logs_created_idx ON audit_logs(created_at DESC);
CREATE INDEX audit_logs_actor_idx ON audit_logs(actor_id);
CREATE INDEX audit_logs_entity_idx ON audit_logs(entity_type, entity_id);

CREATE TABLE moderation_queue (
  id TEXT PRIMARY KEY,
  user_id TEXT REFERENCES users(id) ON DELETE SET NULL,
  project_id TEXT REFERENCES projects(id) ON DELETE SET NULL,
  content_type TEXT NOT NULL,
  content TEXT NOT NULL,
  matched_term TEXT NOT NULL,
  status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending','approved','rejected')),
  created_at TEXT NOT NULL,
  resolved_by TEXT REFERENCES users(id) ON DELETE SET NULL,
  resolved_at TEXT
);
CREATE INDEX moderation_queue_status_idx ON moderation_queue(status, created_at DESC);
`;

export const MIGRATIONS = Object.freeze([
  Object.freeze({ version: 1, name: 'initial_schema', sql: INITIAL_SCHEMA }),
  Object.freeze({
    version: 2,
    name: 'account_lifecycle_deleted_status',
    disableForeignKeys: true,
    sql: `
      CREATE TABLE users_v2 (
        id TEXT PRIMARY KEY,
        phone TEXT UNIQUE,
        nickname TEXT NOT NULL CHECK (length(nickname) BETWEEN 2 AND 16),
        handle TEXT,
        avatar_color TEXT NOT NULL DEFAULT '#F25A36'
          CHECK (avatar_color IN ('#F25A36','#D8A44B','#2E9B8F','#4A78C2','#8A6FD1','#6F9B6A')),
        bio TEXT NOT NULL DEFAULT '' CHECK (length(bio) <= 120),
        role TEXT NOT NULL DEFAULT 'user' CHECK (role IN ('user','admin')),
        status TEXT NOT NULL DEFAULT 'active' CHECK (status IN ('active','disabled','deleted')),
        phone_verified_at TEXT,
        profile_completed INTEGER NOT NULL DEFAULT 0 CHECK (profile_completed IN (0,1)),
        created_at TEXT NOT NULL,
        updated_at TEXT NOT NULL,
        deleted_at TEXT
      );
      INSERT INTO users_v2
        (id, phone, nickname, handle, avatar_color, bio, role, status,
         phone_verified_at, profile_completed, created_at, updated_at, deleted_at)
      SELECT id, phone, nickname, handle, avatar_color, bio, role, status,
             phone_verified_at, profile_completed, created_at, updated_at, NULL
      FROM users;
      DROP TABLE users;
      ALTER TABLE users_v2 RENAME TO users;
      CREATE UNIQUE INDEX users_handle_unique_ci ON users(lower(handle)) WHERE handle IS NOT NULL;
      CREATE INDEX users_role_idx ON users(role);
      CREATE INDEX users_status_idx ON users(status);
    `,
  }),
]);

const RESET_TABLES = [
  'moderation_queue',
  'audit_logs',
  'ops_config',
  'reports',
  'notifications',
  'replies',
  'comment_likes',
  'comments',
  'watch_history',
  'series_follows',
  'follows',
  'favorites',
  'orders',
  'project_tiers',
  'projects',
  'oauth_states',
  'oauth_accounts',
  'sessions',
  'otp_rate_events',
  'otp_codes',
  'creator_profiles',
  'users',
  'schema_migrations',
];

function applyMigrations(db) {
  db.exec(`
    CREATE TABLE IF NOT EXISTS schema_migrations (
      version INTEGER PRIMARY KEY,
      name TEXT NOT NULL,
      applied_at TEXT NOT NULL
    )
  `);
  const applied = new Set(
    db.prepare('SELECT version FROM schema_migrations').all().map((row) => Number(row.version)),
  );
  for (const migration of MIGRATIONS) {
    if (applied.has(migration.version)) continue;
    const foreignKeysOff = migration.disableForeignKeys === true;
    if (foreignKeysOff) db.exec('PRAGMA foreign_keys = OFF');
    try {
      db.exec('BEGIN IMMEDIATE');
      try {
        db.exec(migration.sql);
        if (foreignKeysOff) {
          const violations = db.prepare('PRAGMA foreign_key_check').all();
          if (violations.length) {
            throw new Error(`Foreign key violations after migration ${migration.version}`);
          }
        }
        db.prepare(
          'INSERT INTO schema_migrations (version, name, applied_at) VALUES (?, ?, ?)',
        ).run(migration.version, migration.name, new Date().toISOString());
        db.exec('COMMIT');
      } catch (error) {
        if (db.isTransaction) db.exec('ROLLBACK');
        throw error;
      }
    } finally {
      if (foreignKeysOff) db.exec('PRAGMA foreign_keys = ON');
    }
  }
  db.prepare(
    `INSERT OR IGNORE INTO ops_config (id, announcement, featured_project_id, updated_at)
     VALUES (1, ?, NULL, ?)`,
  ).run(DEFAULT_ANNOUNCEMENT, new Date().toISOString());
}

/**
 * Open SQLite and bring the schema up to date. `reset` is intended for tests
 * and local development only; it drops the server's own tables.
 */
export function openDatabase(databasePath, options = {}) {
  if (typeof databasePath !== 'string' || !databasePath) {
    throw new Error('openDatabase requires a path or :memory:');
  }
  const { reset = false } = options;
  if (databasePath !== ':memory:') {
    fs.mkdirSync(path.dirname(databasePath), { recursive: true, mode: 0o700 });
  }
  const db = new DatabaseSync(databasePath);
  // The database, WAL and SHM files hold phone numbers, OTP hashes, session
  // hashes and private content. SQLite/umask defaults commonly make them
  // world-readable (0644); restrict this process's files to the owner. The
  // best-effort catch keeps unsupported filesystems (e.g. some Windows/FAT
  // volumes) working while POSIX deployments get the protection.
  const restrictDatabaseFiles = () => {
    if (databasePath === ':memory:') return;
    for (const file of [
      databasePath,
      `${databasePath}-wal`,
      `${databasePath}-shm`,
      `${databasePath}-journal`,
    ]) {
      try {
        fs.chmodSync(file, 0o600);
      } catch {
        // Missing sidecars and permission models without POSIX bits are fine.
      }
    }
  };
  try {
    restrictDatabaseFiles();
    db.exec('PRAGMA foreign_keys = ON');
    db.exec('PRAGMA busy_timeout = 5000');
    if (databasePath !== ':memory:') {
      db.exec('PRAGMA journal_mode = WAL');
      db.exec('PRAGMA synchronous = NORMAL');
      // WAL/SHM may have been created by the PRAGMA above.
      restrictDatabaseFiles();
    }
    if (reset) {
      db.exec('PRAGMA foreign_keys = OFF');
      for (const table of RESET_TABLES) {
        db.exec(`DROP TABLE IF EXISTS ${table}`);
      }
      db.exec('PRAGMA foreign_keys = ON');
    }
    applyMigrations(db);
    return db;
  } catch (error) {
    try {
      db.close();
    } catch {
      // Ignore a secondary close error.
    }
    throw error;
  }
}

/**
 * Run a synchronous function in a write transaction. Nested calls use
 * savepoints so service helpers can compose safely.
 */
let savepointSequence = 0;
export function withTransaction(db, fn) {
  if (db.isTransaction) {
    const name = `gongmu_sp_${++savepointSequence}`;
    db.exec(`SAVEPOINT ${name}`);
    try {
      const result = fn();
      db.exec(`RELEASE ${name}`);
      return result;
    } catch (error) {
      try {
        db.exec(`ROLLBACK TO ${name}`);
        db.exec(`RELEASE ${name}`);
      } catch {
        // Preserve the original error.
      }
      throw error;
    }
  }
  db.exec('BEGIN IMMEDIATE');
  try {
    const result = fn();
    db.exec('COMMIT');
    return result;
  } catch (error) {
    if (db.isTransaction) db.exec('ROLLBACK');
    throw error;
  }
}

export function schemaVersion(db) {
  const row = db
    .prepare('SELECT COALESCE(MAX(version), 0) AS version FROM schema_migrations')
    .get();
  return Number(row.version);
}
