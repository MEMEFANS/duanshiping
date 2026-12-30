import { AVATAR_COLORS } from '../constants.mjs';
import { withTransaction } from '../db.mjs';
import { AppError, conflict, validationError } from '../errors.mjs';
import { nowIso } from '../security.mjs';
import { serializeSelfUser } from '../serializers.mjs';
import {
  hasOwn,
  rejectUnknown,
  stringField,
} from '../validation.mjs';

const PROFILE_FIELDS = ['nickname', 'handle', 'bio', 'avatarColor'];
const HANDLE_RE = /^@[\p{L}\p{N}_]{1,19}$/u;

function normalizeHandle(raw) {
  if (raw === null) return null;
  if (typeof raw !== 'string') throw validationError('handle', 'handle 必须是字符串或 null');
  let clean = raw.trim();
  if (!clean) return null;
  if (!clean.startsWith('@')) clean = `@${clean}`;
  if (clean.length < 2 || clean.length > 20 || !HANDLE_RE.test(clean)) {
    throw validationError('handle', '共幕号需以 @ 开头、总长 2..20，且只能包含文字、数字和下划线');
  }
  return clean;
}

export class AccountService {
  constructor({ db, now = nowIso }) {
    this.db = db;
    this.now = now;
  }

  updateMe(userId, patch) {
    rejectUnknown(patch, PROFILE_FIELDS);
    if (Object.keys(patch).length === 0) {
      throw new AppError('VALIDATION_ERROR', 400, '至少提供一个要修改的字段', { field: 'body' });
    }
    const user = this.db.prepare('SELECT * FROM users WHERE id = ?').get(userId);
    if (!user) throw new AppError('UNAUTHENTICATED', 401, '登录状态无效，请重新登录');
    if (!Number(user.profile_completed) && !hasOwn(patch, 'nickname')) {
      throw new AppError('PROFILE_REQUIRED', 400, '首次登录需要先设置昵称完成资料', {
        field: 'nickname',
      });
    }

    const updates = {};
    if (hasOwn(patch, 'nickname')) {
      updates.nickname = stringField(patch, 'nickname', { required: true, min: 2, max: 16 });
    }
    if (hasOwn(patch, 'handle')) {
      updates.handle = normalizeHandle(patch.handle);
      if (updates.handle !== null) {
        const collision = this.db
          .prepare(
            'SELECT id FROM users WHERE handle IS NOT NULL AND lower(handle) = lower(?) AND id <> ?',
          )
          .get(updates.handle, userId);
        if (collision) throw conflict('HANDLE_TAKEN', '该共幕号已被使用');
      }
    }
    if (hasOwn(patch, 'bio')) {
      updates.bio = stringField(patch, 'bio', { min: 0, max: 120, defaultValue: '' });
    }
    if (hasOwn(patch, 'avatarColor')) {
      if (typeof patch.avatarColor !== 'string') {
        throw validationError('avatarColor', 'avatarColor 必须是颜色字符串');
      }
      const color = patch.avatarColor.trim().toUpperCase();
      if (!AVATAR_COLORS.includes(color)) {
        throw validationError('avatarColor', `avatarColor 只允许：${AVATAR_COLORS.join(' ')}`);
      }
      updates.avatarColor = color;
    }

    const now = this.now();
    const columns = {
      nickname: 'nickname',
      handle: 'handle',
      bio: 'bio',
      avatarColor: 'avatar_color',
    };
    const set = [];
    const values = [];
    for (const [key, value] of Object.entries(updates)) {
      set.push(`${columns[key]} = ?`);
      values.push(value);
    }
    set.push('profile_completed = 1', 'updated_at = ?');
    values.push(now, userId);
    try {
      withTransaction(this.db, () => {
        this.db.prepare(`UPDATE users SET ${set.join(', ')} WHERE id = ?`).run(...values);
      });
    } catch (error) {
      if (error && /UNIQUE constraint failed: users\.handle/i.test(String(error.message))) {
        throw conflict('HANDLE_TAKEN', '该共幕号已被使用');
      }
      throw error;
    }
    const updated = this.db.prepare('SELECT * FROM users WHERE id = ?').get(userId);
    return serializeSelfUser(updated);
  }

  updateCreatorProfile(userId, patch) {
    rejectUnknown(patch, ['studio', 'specialty']);
    if (Object.keys(patch).length === 0) {
      throw new AppError('VALIDATION_ERROR', 400, '至少提供一个要修改的字段', { field: 'body' });
    }
    const existing = this.db
      .prepare('SELECT * FROM creator_profiles WHERE user_id = ?')
      .get(userId);
    let studio = existing ? existing.studio : '';
    let specialty = existing ? existing.specialty : '';
    if (hasOwn(patch, 'studio')) {
      studio = stringField(patch, 'studio', { min: 0, max: 40, defaultValue: '' });
    }
    if (hasOwn(patch, 'specialty')) {
      specialty = stringField(patch, 'specialty', { min: 0, max: 24, defaultValue: '' });
    }
    const now = this.now();
    this.db
      .prepare(
        `INSERT INTO creator_profiles
          (user_id, studio, specialty, verified, followers_count, completed_count, updated_at)
         VALUES (?, ?, ?, 0, 0, 0, ?)
         ON CONFLICT(user_id) DO UPDATE SET
           studio = excluded.studio, specialty = excluded.specialty, updated_at = excluded.updated_at`,
      )
      .run(userId, studio, specialty, now);
    const row = this.db
      .prepare('SELECT * FROM creator_profiles WHERE user_id = ?')
      .get(userId);
    return {
      studio: row.studio,
      specialty: row.specialty,
      verified: Boolean(row.verified),
      updatedAt: row.updated_at,
    };
  }
}
