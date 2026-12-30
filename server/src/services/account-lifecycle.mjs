import { OTP_PURPOSE_ACCOUNT_DELETE } from '../constants.mjs';
import { withTransaction } from '../db.mjs';
import { AppError } from '../errors.mjs';
import { nowIso } from '../security.mjs';
import {
  getCreatorBrief,
  serializeNotification,
  serializeOrder,
  serializeSelfUser,
} from '../serializers.mjs';

function projectRef(row) {
  if (!row) return null;
  return { id: row.id, slug: row.slug, title: row.title, cover: row.cover };
}

export class AccountLifecycleService {
  constructor({ db, auth, audit, now = nowIso }) {
    this.db = db;
    this.auth = auth;
    this.audit = audit;
    this.now = now;
  }

  // ------------------------------------------------------------------
  // Self-service export. Everything below is selected by the caller's own id.
  // Auth tables (sessions, OTP codes, hashes) are deliberately never exported.
  // ------------------------------------------------------------------

  exportUserData(userId) {
    const user = this.db.prepare('SELECT * FROM users WHERE id = ?').get(userId);
    if (!user) throw new AppError('UNAUTHENTICATED', 401, '登录状态无效，请重新登录');

    const creatorProfile = this.db
      .prepare(
        `SELECT studio, specialty, verified, followers_count, completed_count, updated_at
         FROM creator_profiles WHERE user_id = ?`,
      )
      .get(userId);
    const orders = this.db
      .prepare('SELECT * FROM orders WHERE user_id = ? ORDER BY created_at DESC, rowid DESC')
      .all(userId)
      .map((row) => serializeOrder(row, this.db));
    const favorites = this.db
      .prepare(
        `SELECT p.*, f.created_at AS favorited_at
         FROM favorites f JOIN projects p ON p.id = f.project_id
         WHERE f.user_id = ? ORDER BY f.created_at DESC, p.id`,
      )
      .all(userId)
      .map((row) => ({ favoritedAt: row.favorited_at, project: projectRef(row) }));
    const followingCreators = this.db
      .prepare(
        `SELECT creator_id, created_at AS followed_at FROM follows
         WHERE user_id = ? ORDER BY created_at DESC, creator_id`,
      )
      .all(userId)
      .map((row) => ({
        creatorId: row.creator_id,
        followedAt: row.followed_at,
        creator: getCreatorBrief(this.db, row.creator_id),
      }));
    const followingSeries = this.db
      .prepare(
        `SELECT p.*, sf.created_at AS followed_at
         FROM series_follows sf JOIN projects p ON p.id = sf.project_id
         WHERE sf.user_id = ? ORDER BY sf.created_at DESC, p.id`,
      )
      .all(userId)
      .map((row) => ({ followedAt: row.followed_at, project: projectRef(row) }));
    const projectById = this.db.prepare(
      'SELECT id, slug, title, cover FROM projects WHERE id = ?',
    );
    const watchHistory = this.db
      .prepare(
        `SELECT project_id, clip_key, position_ms, updated_at FROM watch_history
         WHERE user_id = ? ORDER BY updated_at DESC, rowid DESC`,
      )
      .all(userId)
      .map((row) => ({
        projectId: row.project_id,
        clipKey: row.clip_key,
        positionMs: Number(row.position_ms),
        updatedAt: row.updated_at,
        project: projectRef(projectById.get(row.project_id)),
      }));
    const notifications = this.db
      .prepare(
        `SELECT * FROM notifications WHERE user_id = ?
         ORDER BY created_at DESC, rowid DESC`,
      )
      .all(userId)
      .map(serializeNotification);
    const comments = this.db
      .prepare(
        `SELECT * FROM comments WHERE user_id = ?
         ORDER BY created_at DESC, rowid DESC`,
      )
      .all(userId)
      .map((row) => ({
        id: row.id,
        projectId: row.project_id,
        project: projectRef(projectById.get(row.project_id)),
        content: row.content,
        createdAt: row.created_at,
        deletedAt: row.deleted_at || null,
      }));
    const replies = this.db
      .prepare(
        `SELECT * FROM replies WHERE user_id = ?
         ORDER BY created_at DESC, rowid DESC`,
      )
      .all(userId)
      .map((row) => ({
        id: row.id,
        parentCommentId: row.parent_comment_id,
        projectId: row.project_id,
        project: projectRef(projectById.get(row.project_id)),
        content: row.content,
        createdAt: row.created_at,
        deletedAt: row.deleted_at || null,
      }));
    const commentLikes = this.db
      .prepare(
        `SELECT cl.comment_id, cl.created_at, c.project_id
         FROM comment_likes cl JOIN comments c ON c.id = cl.comment_id
         WHERE cl.user_id = ? ORDER BY cl.created_at DESC, cl.comment_id`,
      )
      .all(userId)
      .map((row) => ({
        commentId: row.comment_id,
        projectId: row.project_id,
        createdAt: row.created_at,
      }));
    const reports = this.db
      .prepare(
        `SELECT * FROM reports WHERE reporter_id = ?
         ORDER BY created_at DESC, rowid DESC`,
      )
      .all(userId)
      .map((row) => ({
        id: row.id,
        projectId: row.project_id,
        project: projectRef(projectById.get(row.project_id)),
        reason: row.reason,
        detail: row.detail,
        status: row.status,
        createdAt: row.created_at,
        handledAt: row.handled_at || null,
      }));
    const oauthAccounts = this.db
      .prepare(
        `SELECT provider, provider_user_id, created_at FROM oauth_accounts
         WHERE user_id = ? ORDER BY created_at DESC, provider`,
      )
      .all(userId)
      .map((row) => ({
        provider: row.provider,
        providerUserId: row.provider_user_id,
        createdAt: row.created_at,
      }));

    return {
      formatVersion: 1,
      exportedAt: this.now(),
      profile: serializeSelfUser(user),
      creatorProfile: creatorProfile
        ? {
            studio: creatorProfile.studio,
            specialty: creatorProfile.specialty,
            verified: Boolean(creatorProfile.verified),
            followersCount: Number(creatorProfile.followers_count),
            completedCount: Number(creatorProfile.completed_count),
            updatedAt: creatorProfile.updated_at,
          }
        : null,
      oauthAccounts,
      orders,
      favorites,
      followingCreators,
      followingSeries,
      watchHistory,
      notifications,
      comments,
      replies,
      commentLikes,
      reports,
    };
  }

  // ------------------------------------------------------------------
  // Account deletion: OTP re-verification, then a single tombstoning
  // transaction. Admins are protected from self-service deletion.
  // ------------------------------------------------------------------

  async requestDeletion(user, ip = '') {
    const fresh = this.db.prepare('SELECT * FROM users WHERE id = ?').get(user.id);
    if (!fresh || fresh.status !== 'active') {
      throw new AppError('UNAUTHENTICATED', 401, '登录状态无效，请重新登录');
    }
    if (fresh.role === 'admin') {
      throw new AppError(
        'ADMIN_ACCOUNT_PROTECTED',
        409,
        '管理员账号不能通过自助流程注销，请先由运营人员完成管理员交接',
      );
    }
    if (!fresh.phone) {
      throw new AppError(
        'PHONE_REQUIRED_FOR_DELETION',
        409,
        '当前账号未绑定手机号，无法完成 OTP 二次验证；请联系管理员处理注销',
      );
    }
    const result = await this.auth.requestOtp({
      phone: fresh.phone,
      ip,
      purpose: OTP_PURPOSE_ACCOUNT_DELETE,
    });
    return { requested: true, ...result };
  }

  confirmDeletion(userId, code) {
    const checkedUser = this.db.prepare('SELECT * FROM users WHERE id = ?').get(userId);
    if (!checkedUser || checkedUser.status !== 'active') {
      throw new AppError('UNAUTHENTICATED', 401, '登录状态无效，请重新登录');
    }
    if (checkedUser.role === 'admin') {
      throw new AppError('ADMIN_ACCOUNT_PROTECTED', 409, '管理员账号不能通过自助流程注销');
    }
    if (!checkedUser.phone) {
      throw new AppError(
        'PHONE_REQUIRED_FOR_DELETION',
        409,
        '当前账号未绑定手机号，无法完成 OTP 二次验证；请联系管理员处理注销',
      );
    }

    // Deliberately outside the deletion transaction: a wrong code increments
    // attempts and those failures must persist even though no data is deleted.
    const otp = this.auth.checkOtpCode({
      phone: checkedUser.phone,
      purpose: OTP_PURPOSE_ACCOUNT_DELETE,
      code,
    });
    const now = this.now();
    const phone = checkedUser.phone;

    return withTransaction(this.db, () => {
      const fresh = this.db.prepare('SELECT * FROM users WHERE id = ?').get(userId);
      if (
        !fresh ||
        fresh.status !== 'active' ||
        fresh.role === 'admin' ||
        fresh.phone !== phone
      ) {
        throw new AppError('ACCOUNT_STATE_CHANGED', 409, '账号状态已变化，请刷新后重试');
      }
      const consumed = this.db
        .prepare(
          `UPDATE otp_codes SET consumed_at = ?
           WHERE id = ? AND purpose = ? AND consumed_at IS NULL`,
        )
        .run(now, otp.id, OTP_PURPOSE_ACCOUNT_DELETE);
      if (Number(consumed.changes) !== 1) {
        throw new AppError('OTP_INVALID', 400, '验证码无效，请重新获取');
      }

      this.db.prepare('DELETE FROM sessions WHERE user_id = ?').run(userId);
      this.db.prepare('DELETE FROM oauth_accounts WHERE user_id = ?').run(userId);
      this.db.prepare('DELETE FROM favorites WHERE user_id = ?').run(userId);
      this.db.prepare('DELETE FROM series_follows WHERE user_id = ?').run(userId);
      this.db.prepare('DELETE FROM watch_history WHERE user_id = ?').run(userId);
      this.db.prepare('DELETE FROM notifications WHERE user_id = ?').run(userId);
      this.db.prepare('DELETE FROM comment_likes WHERE user_id = ?').run(userId);
      this.db
        .prepare('DELETE FROM follows WHERE user_id = ? OR creator_id = ?')
        .run(userId, userId);
      // Follower counters are caches; rebuild them after removing both sides of
      // this account's follow graph, then remove the tombstoned profile row.
      this.db
        .prepare(
          `UPDATE creator_profiles SET followers_count =
             (SELECT COUNT(*) FROM follows f WHERE f.creator_id = creator_profiles.user_id)`,
        )
        .run();
      this.db.prepare('DELETE FROM creator_profiles WHERE user_id = ?').run(userId);
      this.db
        .prepare('UPDATE reports SET reporter_id = NULL WHERE reporter_id = ?')
        .run(userId);
      this.db
        .prepare('UPDATE moderation_queue SET user_id = NULL WHERE user_id = ?')
        .run(userId);
      this.db.prepare('UPDATE audit_logs SET actor_id = NULL WHERE actor_id = ?').run(userId);
      // Financial records stay for creators/accounting; buyer-authored order
      // messages and direct identifiers are removed. The user row becomes a
      // non-identifying tombstone referenced by orders, projects and comments.
      this.db
        .prepare('UPDATE orders SET message = NULL WHERE user_id = ?')
        .run(userId);
      this.db.prepare('DELETE FROM otp_codes WHERE phone = ?').run(phone);
      this.db.prepare('DELETE FROM otp_rate_events WHERE phone = ?').run(phone);

      const anonymized = this.db
        .prepare(
          `UPDATE users SET phone = NULL, nickname = '已注销用户', handle = NULL,
             avatar_color = '#6F9B6A', bio = '', status = 'deleted',
             phone_verified_at = NULL, profile_completed = 0,
             updated_at = ?, deleted_at = ?
           WHERE id = ? AND status = 'active'`,
        )
        .run(now, now, userId);
      if (Number(anonymized.changes) !== 1) {
        throw new AppError('ACCOUNT_STATE_CHANGED', 409, '账号状态已变化，请刷新后重试');
      }
      this.audit.write({
        actorId: null,
        action: 'account.delete',
        entityType: 'user',
        entityId: userId,
        detail: { selfService: true, method: 'otp_reverified' },
      });
      return { deleted: true, deletedAt: now };
    });
  }
}
