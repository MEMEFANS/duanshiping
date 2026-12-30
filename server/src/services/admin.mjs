import {
  MODERATION_STATUSES,
  NOTIFICATION,
  REPORT_STATUSES,
} from '../constants.mjs';
import { withTransaction } from '../db.mjs';
import { AppError, validationError } from '../errors.mjs';
import { nowIso } from '../security.mjs';
import {
  serializeAdminUser,
  serializeModerationItem,
  serializeProject,
  serializeProjectSummary,
  serializeReport,
} from '../serializers.mjs';
import {
  booleanField,
  enumField,
  hasOwn,
  pageMeta,
  parsePagination,
  rejectUnknown,
  stringField,
} from '../validation.mjs';
import { getProjectById } from './project-access.mjs';

export class AdminService {
  constructor({ db, projects, notifications, audit, moderation, now = nowIso }) {
    this.db = db;
    this.projects = projects;
    this.notifications = notifications;
    this.audit = audit;
    this.moderation = moderation;
    this.now = now;
  }

  getPublicOps() {
    const row = this.db.prepare('SELECT * FROM ops_config WHERE id = 1').get();
    let featured = null;
    if (row && row.featured_project_id) {
      const project = getProjectById(this.db, row.featured_project_id);
      if (project && project.review_status === 'approved' && project.status === 'crowdfunding') {
        featured = serializeProjectSummary(project, this.db);
      }
    }
    return {
      announcement: row ? row.announcement : '',
      featuredProjectId: featured ? featured.id : null,
      featuredProject: featured,
      updatedAt: row ? row.updated_at : null,
    };
  }

  // ------------------------------------------------------------------
  // Project review / moderation of visibility
  // ------------------------------------------------------------------

  reviewProject(actor, projectId, body) {
    rejectUnknown(body, ['approve', 'note']);
    const approve = booleanField(body, 'approve', { required: true });
    const note = stringField(body, 'note', { min: 0, max: 200, defaultValue: '' }) || null;
    return withTransaction(this.db, () => {
      const project = getProjectById(this.db, projectId);
      if (!project) throw new AppError('PROJECT_NOT_FOUND', 404, '项目不存在');
      if (project.review_status !== 'pending') {
        throw new AppError('PROJECT_NOT_PENDING', 409, '该项目当前不在待审核状态');
      }
      const now = this.now();
      const next = approve ? 'approved' : 'rejected';
      this.db
        .prepare(
          `UPDATE projects SET review_status = ?, review_note = ?, updated_at = ?,
             published_at = CASE WHEN ? = 'approved' THEN COALESCE(published_at, ?) ELSE published_at END
           WHERE id = ?`,
        )
        .run(next, note, now, next, now, projectId);
      this.audit.write({
        actorId: actor.id,
        action: 'project.review',
        entityType: 'project',
        entityId: projectId,
        detail: { approve, note, from: 'pending', to: next },
      });
      this.notifications.create(
        {
          userId: project.creator_id,
          type: NOTIFICATION.REVIEW,
          title: approve ? '项目审核通过' : '项目审核未通过',
          body:
            note ||
            (approve
              ? `《${project.title}》已通过审核，现已公开展示。`
              : `《${project.title}》未通过审核，请修改后重新提交。`),
          projectId,
        },
        now,
      );
      return serializeProject(getProjectById(this.db, projectId), this.db);
    });
  }

  unpublishProject(actor, projectId, body = {}) {
    rejectUnknown(body, ['note']);
    const note = hasOwn(body, 'note')
      ? stringField(body, 'note', { required: true, min: 0, max: 200 }) || null
      : undefined;
    return withTransaction(this.db, () => {
      const project = getProjectById(this.db, projectId);
      if (!project) throw new AppError('PROJECT_NOT_FOUND', 404, '项目不存在');
      if (project.review_status !== 'approved') {
        throw new AppError('PROJECT_NOT_APPROVED', 409, '只有已通过审核的项目可以下架');
      }
      const now = this.now();
      const nextNote = note === undefined ? project.review_note : note;
      this.db
        .prepare(
          `UPDATE projects SET review_status = 'unpublished', review_note = ?, updated_at = ?
           WHERE id = ?`,
        )
        .run(nextNote, now, projectId);
      // A taken-down project must not remain the public featured item.
      this.db
        .prepare(
          `UPDATE ops_config SET featured_project_id = NULL, updated_at = ?
           WHERE id = 1 AND featured_project_id = ?`,
        )
        .run(now, projectId);
      this.audit.write({
        actorId: actor.id,
        action: 'project.unpublish',
        entityType: 'project',
        entityId: projectId,
        detail: { from: 'approved', to: 'unpublished', note: nextNote },
      });
      this.notifications.create(
        {
          userId: project.creator_id,
          type: NOTIFICATION.REVIEW,
          title: '项目已下架',
          body: nextNote || `《${project.title}》已由管理员下架，暂时不会公开展示。`,
          projectId,
        },
        now,
      );
      return serializeProject(getProjectById(this.db, projectId), this.db);
    });
  }

  restoreProject(actor, projectId) {
    return withTransaction(this.db, () => {
      const project = getProjectById(this.db, projectId);
      if (!project) throw new AppError('PROJECT_NOT_FOUND', 404, '项目不存在');
      if (project.review_status !== 'unpublished') {
        throw new AppError('PROJECT_NOT_UNPUBLISHED', 409, '只有已下架的项目可以恢复');
      }
      const now = this.now();
      this.db
        .prepare(
          `UPDATE projects SET review_status = 'approved', review_note = NULL, updated_at = ?,
             published_at = COALESCE(published_at, ?)
           WHERE id = ?`,
        )
        .run(now, now, projectId);
      this.audit.write({
        actorId: actor.id,
        action: 'project.restore',
        entityType: 'project',
        entityId: projectId,
        detail: { from: 'unpublished', to: 'approved' },
      });
      this.notifications.create(
        {
          userId: project.creator_id,
          type: NOTIFICATION.REVIEW,
          title: '项目已恢复展示',
          body: `《${project.title}》已恢复公开展示。`,
          projectId,
        },
        now,
      );
      return serializeProject(getProjectById(this.db, projectId), this.db);
    });
  }

  // ------------------------------------------------------------------
  // Reports
  // ------------------------------------------------------------------

  listReports(query) {
    const status = query.get('status');
    if (status && !REPORT_STATUSES.includes(status)) {
      throw validationError('status', `status 必须是：${REPORT_STATUSES.join(', ')}`);
    }
    const { page, limit, offset } = parsePagination(query, { defaultLimit: 50, maxLimit: 100 });
    const where = status ? 'WHERE status = ?' : '';
    const params = status ? [status] : [];
    const total = Number(
      this.db.prepare(`SELECT COUNT(*) AS count FROM reports ${where}`).get(...params).count,
    );
    const rows = this.db
      .prepare(
        `SELECT * FROM reports ${where} ORDER BY created_at DESC, rowid DESC LIMIT ? OFFSET ?`,
      )
      .all(...params, limit, offset);
    return {
      items: rows.map((row) => serializeReport(row, this.db)),
      pagination: pageMeta(page, limit, total),
    };
  }

  resolveReport(actor, reportId, body) {
    rejectUnknown(body, ['dismissed']);
    const dismissed = booleanField(body, 'dismissed', { required: true });
    return withTransaction(this.db, () => {
      const report = this.db.prepare('SELECT * FROM reports WHERE id = ?').get(reportId);
      if (!report) throw new AppError('REPORT_NOT_FOUND', 404, '举报不存在');
      if (report.status !== 'pending') {
        throw new AppError('REPORT_ALREADY_HANDLED', 409, '该举报已经处理');
      }
      const now = this.now();
      const status = dismissed ? 'dismissed' : 'resolved';
      this.db
        .prepare(
          `UPDATE reports SET status = ?, handled_by = ?, handled_at = ? WHERE id = ?`,
        )
        .run(status, actor.id, now, reportId);
      this.audit.write({
        actorId: actor.id,
        action: 'report.resolve',
        entityType: 'report',
        entityId: reportId,
        detail: { dismissed, to: status, projectId: report.project_id },
      });
      return serializeReport(this.db.prepare('SELECT * FROM reports WHERE id = ?').get(reportId), this.db);
    });
  }

  // ------------------------------------------------------------------
  // Ops / overview / audit
  // ------------------------------------------------------------------

  setAnnouncement(actor, body) {
    rejectUnknown(body, ['announcement']);
    const announcement = stringField(body, 'announcement', { required: true, min: 0, max: 80 });
    return withTransaction(this.db, () => {
      const before = this.db.prepare('SELECT announcement FROM ops_config WHERE id = 1').get();
      const now = this.now();
      this.db
        .prepare('UPDATE ops_config SET announcement = ?, updated_at = ? WHERE id = 1')
        .run(announcement, now);
      this.audit.write({
        actorId: actor.id,
        action: 'ops.announcement.update',
        entityType: 'ops_config',
        entityId: '1',
        detail: { before: before ? before.announcement : '', after: announcement },
      });
      return this.getPublicOps();
    });
  }

  setFeatured(actor, body) {
    rejectUnknown(body, ['projectId']);
    if (!hasOwn(body, 'projectId') || body.projectId === undefined) {
      throw validationError('projectId', 'projectId 为必填项（传 null 可清除精选）');
    }
    let projectId = null;
    if (body.projectId !== null) {
      projectId = stringField(body, 'projectId', { required: true, min: 1, max: 100 });
    }
    return withTransaction(this.db, () => {
      if (projectId) {
        const project = getProjectById(this.db, projectId);
        if (!project || project.review_status !== 'approved' || project.status !== 'crowdfunding') {
          throw new AppError(
            'FEATURED_PROJECT_INVALID',
            422,
            '精选项目必须是已通过审核且处于众筹中的项目',
          );
        }
      }
      const before = this.db.prepare('SELECT featured_project_id FROM ops_config WHERE id = 1').get();
      const now = this.now();
      this.db
        .prepare('UPDATE ops_config SET featured_project_id = ?, updated_at = ? WHERE id = 1')
        .run(projectId, now);
      this.audit.write({
        actorId: actor.id,
        action: 'ops.featured.update',
        entityType: 'ops_config',
        entityId: '1',
        detail: { before: before ? before.featured_project_id : null, after: projectId },
      });
      return this.getPublicOps();
    });
  }

  overview() {
    const count = (sql, ...params) => Number(this.db.prepare(sql).get(...params).count);
    const nowMs = Date.now();
    const sevenDaysAgo = new Date(nowMs - 7 * 24 * 60 * 60 * 1000).toISOString();
    const projectsByReview = {};
    for (const row of this.db
      .prepare('SELECT review_status, COUNT(*) AS count FROM projects WHERE deleted_at IS NULL GROUP BY review_status')
      .all()) {
      projectsByReview[row.review_status] = Number(row.count);
    }
    const projectsByStatus = {};
    for (const row of this.db
      .prepare('SELECT status, COUNT(*) AS count FROM projects WHERE deleted_at IS NULL GROUP BY status')
      .all()) {
      projectsByStatus[row.status] = Number(row.count);
    }
    return {
      generatedAt: this.now(),
      users: {
        total: count('SELECT COUNT(*) AS count FROM users'),
        active: count("SELECT COUNT(*) AS count FROM users WHERE status = 'active'"),
        admins: count("SELECT COUNT(*) AS count FROM users WHERE role = 'admin'"),
        newLast7Days: count('SELECT COUNT(*) AS count FROM users WHERE created_at >= ?', sevenDaysAgo),
      },
      projects: {
        total: count('SELECT COUNT(*) AS count FROM projects WHERE deleted_at IS NULL'),
        pending: projectsByReview.pending || 0,
        approved: projectsByReview.approved || 0,
        rejected: projectsByReview.rejected || 0,
        unpublished: projectsByReview.unpublished || 0,
        crowdfunding: projectsByStatus.crowdfunding || 0,
        production: projectsByStatus.production || 0,
        released: projectsByStatus.released || 0,
      },
      orders: {
        total: count('SELECT COUNT(*) AS count FROM orders'),
        paid: count("SELECT COUNT(*) AS count FROM orders WHERE status = 'paid'"),
        raised: Number(
          this.db
            .prepare("SELECT COALESCE(SUM(amount), 0) AS raised FROM orders WHERE status = 'paid'")
            .get().raised,
        ),
      },
      engagement: {
        comments: count('SELECT COUNT(*) AS count FROM comments WHERE deleted_at IS NULL'),
        favorites: count('SELECT COUNT(*) AS count FROM favorites'),
        follows: count('SELECT COUNT(*) AS count FROM follows'),
        seriesFollows: count('SELECT COUNT(*) AS count FROM series_follows'),
        notifications: count('SELECT COUNT(*) AS count FROM notifications'),
        pendingReports: count("SELECT COUNT(*) AS count FROM reports WHERE status = 'pending'"),
        pendingModeration: count("SELECT COUNT(*) AS count FROM moderation_queue WHERE status = 'pending'"),
      },
    };
  }

  // ------------------------------------------------------------------
  // Users (admin list + deliberately narrow suspend/activate control)
  // ------------------------------------------------------------------

  listUsers(query) {
    const q = (query.get('q') || '').trim();
    if (q.length > 40) throw validationError('q', 'q 不能超过 40 个字符');
    const status = query.get('status') || '';
    if (status && !['active', 'disabled', 'deleted'].includes(status)) {
      throw validationError('status', 'status 必须是 active、disabled 或 deleted');
    }
    const role = query.get('role') || '';
    if (role && !['user', 'admin'].includes(role)) {
      throw validationError('role', 'role 必须是 user 或 admin');
    }
    const { page, limit, offset } = parsePagination(query, { defaultLimit: 30, maxLimit: 100 });
    const where = [];
    const params = [];
    if (q) {
      where.push(
        `(instr(lower(u.nickname), lower(?)) > 0
          OR instr(lower(COALESCE(u.handle, '')), lower(?)) > 0
          OR instr(COALESCE(u.phone, ''), ?) > 0)`,
      );
      params.push(q, q, q);
    }
    if (status) {
      where.push('u.status = ?');
      params.push(status);
    }
    if (role) {
      where.push('u.role = ?');
      params.push(role);
    }
    const whereSql = where.length ? `WHERE ${where.join(' AND ')}` : '';
    const now = this.now();
    const total = Number(
      this.db.prepare(`SELECT COUNT(*) AS count FROM users u ${whereSql}`).get(...params).count,
    );
    const rows = this.db
      .prepare(
        `SELECT u.*,
           (SELECT COUNT(*) FROM sessions s
            WHERE s.user_id = u.id AND s.revoked_at IS NULL AND s.expires_at > ?) AS active_session_count
         FROM users u ${whereSql}
         ORDER BY u.created_at DESC, u.id DESC LIMIT ? OFFSET ?`,
      )
      .all(now, ...params, limit, offset);
    return {
      items: rows.map(serializeAdminUser),
      pagination: pageMeta(page, limit, total),
    };
  }

  setUserStatus(actor, userId, body) {
    rejectUnknown(body, ['status']);
    const status = enumField(body, 'status', ['active', 'disabled'], { required: true });
    return withTransaction(this.db, () => {
      const target = this.db.prepare('SELECT * FROM users WHERE id = ?').get(userId);
      if (!target) throw new AppError('USER_NOT_FOUND', 404, '用户不存在');
      if (target.id === actor.id) {
        throw new AppError('CANNOT_CHANGE_SELF_STATUS', 409, '不能停用或启用当前登录的管理员账号');
      }
      if (target.status === 'deleted') {
        throw new AppError('ACCOUNT_DELETED', 409, '已注销账号不能恢复或修改状态');
      }
      if (target.role === 'admin') {
        throw new AppError('ADMIN_ACCOUNT_PROTECTED', 409, '管理员账号状态不能通过此接口修改');
      }
      const now = this.now();
      let changed = false;
      let revokedSessions = 0;
      if (target.status !== status) {
        this.db
          .prepare('UPDATE users SET status = ?, updated_at = ? WHERE id = ?')
          .run(status, now, target.id);
        if (status === 'disabled') {
          const revoked = this.db
            .prepare(
              'UPDATE sessions SET revoked_at = ? WHERE user_id = ? AND revoked_at IS NULL',
            )
            .run(now, target.id);
          revokedSessions = Number(revoked.changes);
        }
        this.audit.write({
          actorId: actor.id,
          action: 'user.status.update',
          entityType: 'user',
          entityId: target.id,
          detail: { before: target.status, after: status, revokedSessions },
        });
        changed = true;
      }
      const updated = this.db
        .prepare(
          `SELECT u.*,
             (SELECT COUNT(*) FROM sessions s
              WHERE s.user_id = u.id AND s.revoked_at IS NULL AND s.expires_at > ?) AS active_session_count
           FROM users u WHERE u.id = ?`,
        )
        .get(now, target.id);
      return { user: serializeAdminUser(updated), changed };
    });
  }

  // ------------------------------------------------------------------
  // Manual moderation queue (local provider)
  // ------------------------------------------------------------------

  listModeration(query) {
    const status = query.get('status') || 'pending';
    if (!MODERATION_STATUSES.includes(status)) {
      throw validationError('status', `status 必须是：${MODERATION_STATUSES.join(', ')}`);
    }
    const { page, limit, offset } = parsePagination(query, { defaultLimit: 50, maxLimit: 100 });
    const total = Number(
      this.db
        .prepare('SELECT COUNT(*) AS count FROM moderation_queue WHERE status = ?')
        .get(status).count,
    );
    const rows = this.db
      .prepare(
        `SELECT * FROM moderation_queue WHERE status = ?
         ORDER BY created_at DESC, rowid DESC LIMIT ? OFFSET ?`,
      )
      .all(status, limit, offset);
    return {
      items: rows.map(serializeModerationItem),
      pagination: pageMeta(page, limit, total),
    };
  }

  resolveModeration(actor, queueId, body) {
    rejectUnknown(body, ['approve']);
    const approve = booleanField(body, 'approve', { required: true });
    return withTransaction(this.db, () => {
      const item = this.db.prepare('SELECT * FROM moderation_queue WHERE id = ?').get(queueId);
      if (!item) throw new AppError('MODERATION_ITEM_NOT_FOUND', 404, '审核队列项不存在');
      if (item.status !== 'pending') {
        throw new AppError('MODERATION_ITEM_ALREADY_HANDLED', 409, '该审核队列项已经处理');
      }
      const now = this.now();
      const status = approve ? 'approved' : 'rejected';
      this.db
        .prepare(
          `UPDATE moderation_queue SET status = ?, resolved_by = ?, resolved_at = ? WHERE id = ?`,
        )
        .run(status, actor.id, now, queueId);
      this.audit.write({
        actorId: actor.id,
        action: 'moderation.resolve',
        entityType: 'moderation_queue',
        entityId: queueId,
        detail: { approve, status, projectId: item.project_id, contentType: item.content_type },
      });
      return serializeModerationItem(
        this.db.prepare('SELECT * FROM moderation_queue WHERE id = ?').get(queueId),
      );
    });
  }
}
