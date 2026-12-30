import { WATCH_HISTORY_LIMIT } from '../constants.mjs';
import { withTransaction } from '../db.mjs';
import { AppError, validationError } from '../errors.mjs';
import { nowIso } from '../security.mjs';
import {
  getCreatorBrief,
  serializeProjectSummary,
} from '../serializers.mjs';
import {
  getProjectById,
  requireVisibleProject,
} from './project-access.mjs';
import { hasOwn } from '../validation.mjs';

export class SocialService {
  constructor({ db, now = nowIso }) {
    this.db = db;
    this.now = now;
  }

  // ---- Favorites ----

  setFavorite(user, projectId, active) {
    const project = getProjectById(this.db, projectId);
    if (!project) throw new AppError('PROJECT_NOT_FOUND', 404, '项目不存在');
    if (active) {
      requireVisibleProject(this.db, projectId, user);
      this.db
        .prepare('INSERT OR IGNORE INTO favorites (user_id, project_id, created_at) VALUES (?, ?, ?)')
        .run(user.id, projectId, this.now());
    } else {
      this.db
        .prepare('DELETE FROM favorites WHERE user_id = ? AND project_id = ?')
        .run(user.id, projectId);
    }
    return { favorited: Boolean(active), projectId };
  }

  listFavorites(userId) {
    const rows = this.db
      .prepare(
        `SELECT p.* FROM favorites f JOIN projects p ON p.id = f.project_id
         WHERE f.user_id = ? AND p.review_status = 'approved' AND p.deleted_at IS NULL
         ORDER BY f.created_at DESC, p.id DESC`,
      )
      .all(userId);
    const items = rows.map((row) => serializeProjectSummary(row, this.db));
    return { items, total: items.length };
  }

  // ---- Creator follows ----

  setCreatorFollow(user, creatorId, active) {
    if (creatorId === user.id) {
      throw new AppError('CANNOT_FOLLOW_SELF', 400, '不能关注自己');
    }
    const creator = this.db
      .prepare('SELECT id, status FROM users WHERE id = ?')
      .get(creatorId);
    if (!creator) throw new AppError('CREATOR_NOT_FOUND', 404, '创作者不存在');
    if (active && creator.status !== 'active') {
      throw new AppError('CREATOR_NOT_FOUND', 404, '创作者不存在');
    }
    withTransaction(this.db, () => {
      if (active) {
        this.db
          .prepare('INSERT OR IGNORE INTO follows (user_id, creator_id, created_at) VALUES (?, ?, ?)')
          .run(user.id, creatorId, this.now());
      } else {
        this.db
          .prepare('DELETE FROM follows WHERE user_id = ? AND creator_id = ?')
          .run(user.id, creatorId);
      }
      this.db
        .prepare(
          `INSERT OR IGNORE INTO creator_profiles
            (user_id, studio, specialty, verified, followers_count, completed_count, updated_at)
           VALUES (?, '', '', 0, 0, 0, ?)`,
        )
        .run(creatorId, this.now());
      this.db
        .prepare(
          `UPDATE creator_profiles
           SET followers_count = (SELECT COUNT(*) FROM follows WHERE creator_id = ?)
           WHERE user_id = ?`,
        )
        .run(creatorId, creatorId);
    });
    const count = this.db
      .prepare('SELECT COUNT(*) AS count FROM follows WHERE creator_id = ?')
      .get(creatorId);
    return { following: Boolean(active), creatorId, followersCount: Number(count.count) };
  }

  listFollowingCreators(userId) {
    const rows = this.db
      .prepare(
        `SELECT f.creator_id, f.created_at AS followed_at
         FROM follows f JOIN users u ON u.id = f.creator_id
         WHERE f.user_id = ? AND u.status = 'active'
         ORDER BY f.created_at DESC, f.creator_id DESC`,
      )
      .all(userId);
    const following = this.db
      .prepare('SELECT COUNT(*) AS count FROM follows WHERE user_id = ?')
      .get(userId);
    const items = rows
      .map((row) => {
        const creator = getCreatorBrief(this.db, row.creator_id);
        return creator ? { ...creator, followedAt: row.followed_at } : null;
      })
      .filter(Boolean);
    return { items, total: items.length, followingCount: Number(following.count) };
  }

  // ---- Series follows ----

  setSeriesFollow(user, projectId, active) {
    const project = getProjectById(this.db, projectId);
    if (!project) throw new AppError('PROJECT_NOT_FOUND', 404, '项目不存在');
    if (active) {
      requireVisibleProject(this.db, projectId, user);
      this.db
        .prepare(
          'INSERT OR IGNORE INTO series_follows (user_id, project_id, created_at) VALUES (?, ?, ?)',
        )
        .run(user.id, projectId, this.now());
    } else {
      this.db
        .prepare('DELETE FROM series_follows WHERE user_id = ? AND project_id = ?')
        .run(user.id, projectId);
    }
    return { following: Boolean(active), projectId };
  }

  listFollowingSeries(userId) {
    const rows = this.db
      .prepare(
        `SELECT p.*, sf.created_at AS followed_at
         FROM series_follows sf JOIN projects p ON p.id = sf.project_id
         WHERE sf.user_id = ? AND p.review_status = 'approved' AND p.deleted_at IS NULL
         ORDER BY sf.created_at DESC, p.id DESC`,
      )
      .all(userId);
    const items = rows.map((row) => ({
      ...serializeProjectSummary(row, this.db),
      followedAt: row.followed_at,
    }));
    return { items, total: items.length };
  }

  // ---- Watch history ----

  upsertWatchHistory(user, projectId, input) {
    requireVisibleProject(this.db, projectId, user);
    let clipKey;
    if (!hasOwn(input, 'clipKey')) throw validationError('clipKey', 'clipKey 为必填项');
    if (typeof input.clipKey !== 'string') throw validationError('clipKey', 'clipKey 必须是字符串');
    clipKey = input.clipKey.trim();
    if (!clipKey || clipKey.length > 80 || /[\s\u0000-\u001f\u007f]/u.test(clipKey)) {
      throw validationError('clipKey', 'clipKey 长度需为 1..80，且不能包含空白或控制字符');
    }
    const positionMs = input.positionMs;
    if (
      typeof positionMs !== 'number' ||
      !Number.isSafeInteger(positionMs) ||
      positionMs < 0 ||
      positionMs > 86_400_000
    ) {
      throw validationError('positionMs', 'positionMs 必须是 0..86400000 之间的整数');
    }
    const now = this.now();
    withTransaction(this.db, () => {
      this.db
        .prepare(
          `INSERT INTO watch_history (user_id, project_id, clip_key, position_ms, updated_at)
           VALUES (?, ?, ?, ?, ?)
           ON CONFLICT(user_id, project_id, clip_key) DO UPDATE SET
             position_ms = excluded.position_ms, updated_at = excluded.updated_at`,
        )
        .run(user.id, projectId, clipKey, positionMs, now);
      this.db
        .prepare(
          `DELETE FROM watch_history
           WHERE user_id = ?
             AND NOT (project_id = ? AND clip_key = ?)
             AND rowid NOT IN (
               SELECT rowid FROM watch_history WHERE user_id = ?
               ORDER BY updated_at DESC, rowid DESC LIMIT ?
             )`,
        )
        .run(user.id, projectId, clipKey, user.id, WATCH_HISTORY_LIMIT);
    });
    return { projectId, clipKey, positionMs, updatedAt: now };
  }

  listWatchHistory(userId) {
    const rows = this.db
      .prepare(
        `SELECT p.*, wh.clip_key AS history_clip_key, wh.position_ms AS history_position_ms,
                wh.updated_at AS history_updated_at
         FROM watch_history wh JOIN projects p ON p.id = wh.project_id
         WHERE wh.user_id = ? AND p.review_status = 'approved' AND p.deleted_at IS NULL
         ORDER BY wh.updated_at DESC, wh.rowid DESC`,
      )
      .all(userId);
    const items = rows.map((row) => ({
      clipKey: row.history_clip_key,
      positionMs: Number(row.history_position_ms),
      updatedAt: row.history_updated_at,
      project: serializeProjectSummary(row, this.db),
    }));
    return { items, total: items.length };
  }
}
