import {
  GENRES,
  MAX_PROJECT_MILESTONES,
  MAX_PROJECT_TIERS,
  MAX_PROJECT_UPDATES,
  NOTIFICATION,
  PROJECT_STATUSES,
  REVIEW_STATUSES,
} from '../constants.mjs';
import { withTransaction } from '../db.mjs';
import { AppError, conflict, validationError } from '../errors.mjs';
import { newId, nowIso } from '../security.mjs';
import {
  serializeOrder,
  serializeProject,
  serializeProjectSummary,
  serializeReport,
} from '../serializers.mjs';
import {
  assertObject,
  booleanField,
  dateField,
  enumField,
  hasOwn,
  integerField,
  pageMeta,
  parsePagination,
  rejectUnknown,
  stringArrayField,
  stringField,
} from '../validation.mjs';
import {
  getProjectById,
  requireOwnedProject,
  requireVisibleProject,
} from './project-access.mjs';

const CREATE_FIELDS = [
  'slug',
  'title',
  'tagline',
  'synopsis',
  'genre',
  'genres',
  'cover',
  'goal',
  'endAt',
  'status',
  'episodeCount',
  'duration',
  'tools',
  'creatorNote',
  'highlights',
  'milestones',
  'tiers',
];
const UPDATE_FIELDS = CREATE_FIELDS.filter((field) => field !== 'slug');
const TIER_FIELDS = [
  'id',
  'title',
  'description',
  'price',
  'limitCount',
  'limit',
  'estimatedDelivery',
  'perks',
  'popular',
];
const UPDATE_FIELDS_ALLOWED = ['title', 'content', 'pinned'];
const SLUG_RE = /^[a-z0-9]+(?:-[a-z0-9]+)*$/;
const SORTS = new Set(['latest', 'popular', 'ending', 'progress']);

function parseJsonArray(value, fallback = []) {
  try {
    const parsed = JSON.parse(value);
    return Array.isArray(parsed) ? parsed : fallback;
  } catch {
    return fallback;
  }
}

function normalizeHighlights(value) {
  if (value === undefined) return [];
  if (!Array.isArray(value) || value.length > 6) {
    throw validationError('highlights', 'highlights 必须是最多 6 项的数组');
  }
  return value.map((item, index) => {
    if (item === null || typeof item !== 'object' || Array.isArray(item)) {
      throw validationError('highlights', `highlights[${index}] 必须是对象`);
    }
    rejectUnknown(item, ['label', 'text']);
    return {
      label: stringField(item, 'label', { required: true, min: 1, max: 16 }),
      text: stringField(item, 'text', { required: true, min: 1, max: 60 }),
    };
  });
}

function normalizeMilestones(value) {
  if (value === undefined) return [];
  if (!Array.isArray(value) || value.length > MAX_PROJECT_MILESTONES) {
    throw validationError('milestones', `milestones 必须是最多 ${MAX_PROJECT_MILESTONES} 项的数组`);
  }
  const seen = new Set();
  return value.map((item, index) => {
    if (item === null || typeof item !== 'object' || Array.isArray(item)) {
      throw validationError('milestones', `milestones[${index}] 必须是对象`);
    }
    rejectUnknown(item, ['id', 'title', 'description', 'targetDate', 'done']);
    const id = hasOwn(item, 'id') && item.id !== undefined
      ? stringField(item, 'id', {
          required: true,
          min: 1,
          max: 64,
          pattern: /^[A-Za-z0-9_.:-]+$/,
          patternMessage: 'milestone id 只能包含字母、数字、下划线、点、冒号和连字符',
        })
      : newId('ms');
    if (seen.has(id)) throw validationError('milestones', `milestone id 重复：${id}`);
    seen.add(id);
    return {
      id,
      title: stringField(item, 'title', { required: true, min: 2, max: 40 }),
      description: stringField(item, 'description', { min: 0, max: 200, defaultValue: '' }),
      targetDate: dateField(item, 'targetDate', { required: true }),
      done: booleanField(item, 'done', { defaultValue: false }),
    };
  });
}

function validateTierInput(item, index, { allowId }) {
  const key = `tiers[${index}]`;
  if (item === null || typeof item !== 'object' || Array.isArray(item)) {
    throw validationError('tiers', `${key} 必须是对象`);
  }
  rejectUnknown(item, TIER_FIELDS);
  let id;
  if (hasOwn(item, 'id') && item.id !== undefined) {
    if (!allowId) throw validationError('tiers', `${key}.id 不允许由客户端在创建时指定`);
    id = stringField(item, 'id', { required: true, min: 1, max: 80 });
  }
  const title = stringField(item, 'title', { required: true, min: 2, max: 24 });
  const description = stringField(item, 'description', { required: true, min: 2, max: 200 });
  const price = integerField(item, 'price', { required: true, min: 10, max: 200000 });
  let limitCount;
  const hasLimitCount = hasOwn(item, 'limitCount') && item.limitCount !== undefined;
  const hasLimitAlias = hasOwn(item, 'limit') && item.limit !== undefined;
  if (hasLimitCount && hasLimitAlias && item.limitCount !== item.limit) {
    throw validationError('tiers', `${key}.limit 与 limitCount 不一致`);
  }
  if (hasLimitCount || hasLimitAlias) {
    const rawLimit = hasLimitCount ? item.limitCount : item.limit;
    if (rawLimit === null) {
      limitCount = null;
    } else {
      limitCount = integerField(
        hasLimitCount ? item : { limitCount: rawLimit },
        'limitCount',
        { required: true, min: 1, max: 100000 },
      );
    }
  } else {
    limitCount = null;
  }
  const estimatedDelivery = stringField(item, 'estimatedDelivery', {
    required: true,
    min: 1,
    max: 40,
  });
  const perks = stringArrayField(item, 'perks', {
    defaultValue: [],
    maxItems: 8,
    minItem: 1,
    maxItem: 30,
  });
  const popular = booleanField(item, 'popular', { defaultValue: false });
  return {
    id,
    title,
    description,
    price,
    limitCount,
    estimatedDelivery,
    perks,
    popular,
  };
}

function validateTierList(raw, { allowIds }) {
  if (!Array.isArray(raw) || raw.length < 1 || raw.length > MAX_PROJECT_TIERS) {
    throw validationError('tiers', `tiers 必须包含 1..${MAX_PROJECT_TIERS} 个档位`);
  }
  const tiers = raw.map((item, index) => validateTierInput(item, index, { allowId: allowIds }));
  if (allowIds) {
    const seen = new Set();
    for (const tier of tiers) {
      if (!tier.id) continue;
      if (seen.has(tier.id)) throw validationError('tiers', `档位 id 重复：${tier.id}`);
      seen.add(tier.id);
    }
  }
  return tiers;
}

function commentAuthor(db, userId) {
  const row = db
    .prepare('SELECT id, nickname, handle, avatar_color FROM users WHERE id = ?')
    .get(userId);
  return row
    ? { id: row.id, nickname: row.nickname, handle: row.handle, avatarColor: row.avatar_color }
    : { id: userId, nickname: '已注销用户', handle: null, avatarColor: '#6F9B6A' };
}

export class ProjectService {
  constructor({
    db,
    config,
    payments,
    moderation,
    notifications,
    audit,
    now = nowIso,
  }) {
    this.db = db;
    this.config = config;
    this.payments = payments;
    this.moderation = moderation;
    this.notifications = notifications;
    this.audit = audit;
    this.now = now;
  }

  // ------------------------------------------------------------------
  // Project listing / details
  // ------------------------------------------------------------------

  _listProjects(query, { publicOnly = false, creatorId = null } = {}) {
    const where = ['p.deleted_at IS NULL'];
    const params = [];
    if (publicOnly) where.push("p.review_status = 'approved'");
    if (creatorId) {
      where.push('p.creator_id = ?');
      params.push(creatorId);
    }
    const q = (query.get('q') || '').trim();
    if (q.length > 60) throw validationError('q', 'q 不能超过 60 个字符');
    if (q) {
      const searchColumns = [
        'p.title',
        'p.tagline',
        'p.synopsis',
        'p.genre',
        'u.nickname',
        "COALESCE(cp.studio, '')",
      ];
      where.push(
        `(${searchColumns.map((column) => `instr(lower(${column}), lower(?)) > 0`).join(' OR ')})`,
      );
      for (let i = 0; i < searchColumns.length; i += 1) params.push(q);
    }
    const genre = (query.get('genre') || '').trim();
    if (genre) {
      if (genre.length > 20) throw validationError('genre', 'genre 不能超过 20 个字符');
      where.push(
        `(p.genre = ? OR EXISTS (SELECT 1 FROM json_each(p.genres_json) g WHERE g.value = ?))`,
      );
      params.push(genre, genre);
    }
    if (!publicOnly) {
      const reviewStatus = query.get('reviewStatus');
      if (reviewStatus) {
        if (!REVIEW_STATUSES.includes(reviewStatus)) {
          throw validationError('reviewStatus', `reviewStatus 必须是：${REVIEW_STATUSES.join(', ')}`);
        }
        where.push('p.review_status = ?');
        params.push(reviewStatus);
      }
    }
    const status = query.get('status');
    if (status) {
      if (!PROJECT_STATUSES.includes(status)) {
        throw validationError('status', `status 必须是：${PROJECT_STATUSES.join(', ')}`);
      }
      where.push('p.status = ?');
      params.push(status);
    }
    let sort = query.get('sort') || 'latest';
    if (sort === 'recent') sort = 'latest';
    if (!SORTS.has(sort)) throw validationError('sort', 'sort 必须是 latest、popular、ending 或 progress');
    const { page, limit, offset } = parsePagination(query, { defaultLimit: 20, maxLimit: 50 });
    const from = `FROM projects p JOIN users u ON u.id = p.creator_id
                  LEFT JOIN creator_profiles cp ON cp.user_id = p.creator_id`;
    const whereSql = where.join(' AND ');
    const total = Number(
      this.db.prepare(`SELECT COUNT(*) AS count ${from} WHERE ${whereSql}`).get(...params).count,
    );

    let orderSql;
    const queryParams = [...params];
    if (sort === 'popular') {
      orderSql = 'p.supporters DESC, p.raised DESC, p.created_at DESC, p.id DESC';
    } else if (sort === 'ending') {
      orderSql = `CASE WHEN p.status = 'crowdfunding' AND p.end_at >= ? THEN 0 ELSE 1 END,
                  CASE WHEN p.status = 'crowdfunding' AND p.end_at >= ? THEN p.end_at ELSE NULL END ASC,
                  p.created_at DESC, p.id DESC`;
      const now = this.now();
      queryParams.push(now, now);
    } else if (sort === 'progress') {
      orderSql = 'CAST(p.raised AS REAL) / p.goal DESC, p.raised DESC, p.created_at DESC, p.id DESC';
    } else {
      orderSql = 'COALESCE(p.published_at, p.created_at) DESC, p.created_at DESC, p.id DESC';
    }
    const rows = this.db
      .prepare(`SELECT p.* ${from} WHERE ${whereSql} ORDER BY ${orderSql} LIMIT ? OFFSET ?`)
      .all(...queryParams, limit, offset);
    return {
      items: rows.map((row) => serializeProjectSummary(row, this.db)),
      pagination: pageMeta(page, limit, total),
    };
  }

  listPublicProjects(query) {
    return this._listProjects(query, { publicOnly: true });
  }

  listMyProjects(userId, query) {
    return this._listProjects(query, { creatorId: userId });
  }

  listAdminProjects(query) {
    return this._listProjects(query);
  }

  getPublicProject(slug, user = null) {
    const row = requireVisibleProject(this.db, slug, user, { bySlug: true });
    return serializeProject(row, this.db);
  }

  getCreatorPage(creatorId, viewer = null) {
    const row = this.db
      .prepare(
        `SELECT u.*, COALESCE(cp.studio, '') AS studio,
                COALESCE(cp.specialty, '') AS specialty,
                COALESCE(cp.verified, 0) AS verified
         FROM users u LEFT JOIN creator_profiles cp ON cp.user_id = u.id
         WHERE u.id = ? AND u.status = 'active'`,
      )
      .get(creatorId);
    if (!row) throw new AppError('CREATOR_NOT_FOUND', 404, '创作者不存在');
    const followers = Number(
      this.db.prepare('SELECT COUNT(*) AS count FROM follows WHERE creator_id = ?').get(creatorId).count,
    );
    const following = Number(
      this.db.prepare('SELECT COUNT(*) AS count FROM follows WHERE user_id = ?').get(creatorId).count,
    );
    const projectRows = this.db
      .prepare(
        `SELECT * FROM projects
         WHERE creator_id = ? AND review_status = 'approved' AND deleted_at IS NULL
         ORDER BY COALESCE(published_at, created_at) DESC, created_at DESC`,
      )
      .all(creatorId);
    const completedCount = Number(
      this.db
        .prepare(
          `SELECT COUNT(*) AS count FROM projects
           WHERE creator_id = ? AND review_status = 'approved' AND status = 'released'
             AND deleted_at IS NULL`,
        )
        .get(creatorId).count,
    );
    const isFollowing = viewer
      ? Boolean(
          this.db
            .prepare('SELECT 1 AS ok FROM follows WHERE user_id = ? AND creator_id = ?')
            .get(viewer.id, creatorId),
        )
      : false;
    return {
      id: row.id,
      nickname: row.nickname,
      handle: row.handle,
      avatarColor: row.avatar_color,
      bio: row.bio,
      studio: row.studio,
      specialty: row.specialty,
      verified: Boolean(row.verified),
      createdAt: row.created_at,
      followersCount: followers,
      followingCount: following,
      completedCount,
      projectCount: projectRows.length,
      isFollowing,
      projects: projectRows.map((project) => serializeProjectSummary(project, this.db)),
    };
  }

  // ------------------------------------------------------------------
  // Project creation / editing / review submission
  // ------------------------------------------------------------------

  _generateSlug() {
    for (let i = 0; i < 10; i += 1) {
      const slug = `project-${newId('p').split('_')[1]}`;
      if (!this.db.prepare('SELECT 1 AS ok FROM projects WHERE slug = ?').get(slug)) return slug;
    }
    throw new AppError('SLUG_GENERATION_FAILED', 500, '无法生成项目短链，请重试');
  }

  createProject(user, body) {
    rejectUnknown(body, CREATE_FIELDS);
    const title = stringField(body, 'title', { required: true, min: 2, max: 24 });
    const tagline = stringField(body, 'tagline', { required: true, min: 6, max: 36 });
    const synopsis = stringField(body, 'synopsis', { required: true, min: 30, max: 1200 });
    const genre = enumField(body, 'genre', GENRES, { defaultValue: '其他' });
    const genresRaw = stringArrayField(body, 'genres', {
      defaultValue: [genre],
      minItems: 1,
      maxItems: 4,
      minItem: 1,
      maxItem: 16,
    });
    const genres = [...new Set(genresRaw)];
    const cover = stringField(body, 'cover', {
      min: 1,
      max: 200,
      defaultValue: 'midnight-letter',
    });
    const goal = integerField(body, 'goal', { required: true, min: 3000, max: 5000000 });
    const endAt = dateField(body, 'endAt', { required: true });
    if (Date.parse(endAt) <= Date.now()) {
      throw validationError('endAt', 'endAt 必须是未来的时间');
    }
    if (hasOwn(body, 'status')) {
      enumField(body, 'status', ['crowdfunding'], { required: true });
    }
    const episodeCount = integerField(body, 'episodeCount', {
      defaultValue: 6,
      min: 1,
      max: 100,
    });
    const duration = stringField(body, 'duration', {
      min: 1,
      max: 40,
      defaultValue: '5–7 分钟 / 集',
    });
    const tools = stringArrayField(body, 'tools', {
      defaultValue: [],
      maxItems: 12,
      minItem: 1,
      maxItem: 30,
    });
    const creatorNote = stringField(body, 'creatorNote', {
      min: 0,
      max: 500,
      defaultValue: '',
    });
    const highlights = normalizeHighlights(body.highlights);
    const milestones = normalizeMilestones(body.milestones);
    const tiers = validateTierList(body.tiers, { allowIds: false });

    let slug;
    if (hasOwn(body, 'slug') && body.slug !== undefined) {
      slug = stringField(body, 'slug', {
        required: true,
        min: 3,
        max: 64,
        pattern: SLUG_RE,
        patternMessage: 'slug 只能使用小写字母、数字和单个连字符',
      });
      if (this.db.prepare('SELECT 1 AS ok FROM projects WHERE slug = ?').get(slug)) {
        throw conflict('SLUG_TAKEN', '项目短链已被使用');
      }
    } else {
      slug = this._generateSlug();
    }
    const now = this.now();
    const projectId = newId('prj');
    try {
      withTransaction(this.db, () => {
        this.db
          .prepare(
            `INSERT INTO projects
              (id, slug, creator_id, title, tagline, synopsis, genre, genres_json, cover,
               goal, raised, supporters, end_at, status, review_status, review_note,
               episode_count, duration, tools_json, creator_note, highlights_json,
               milestones_json, updates_json, created_at, updated_at)
             VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, ?, 'crowdfunding', 'pending', NULL,
                     ?, ?, ?, ?, ?, ?, '[]', ?, ?)`,
          )
          .run(
            projectId,
            slug,
            user.id,
            title,
            tagline,
            synopsis,
            genre,
            JSON.stringify(genres),
            cover,
            goal,
            endAt,
            episodeCount,
            duration,
            JSON.stringify(tools),
            creatorNote,
            JSON.stringify(highlights),
            JSON.stringify(milestones),
            now,
            now,
          );
        tiers.forEach((tier, index) => {
          this.db
            .prepare(
              `INSERT INTO project_tiers
                (id, project_id, title, description, price, limit_count, claimed,
                 estimated_delivery, perks_json, popular, sort_order, created_at, updated_at)
               VALUES (?, ?, ?, ?, ?, ?, 0, ?, ?, ?, ?, ?, ?)`,
            )
            .run(
              newId('tier'),
              projectId,
              tier.title,
              tier.description,
              tier.price,
              tier.limitCount,
              tier.estimatedDelivery,
              JSON.stringify(tier.perks),
              tier.popular ? 1 : 0,
              index,
              now,
              now,
            );
        });
      });
    } catch (error) {
      if (/UNIQUE constraint failed: projects\.slug/i.test(String(error.message))) {
        throw conflict('SLUG_TAKEN', '项目短链已被使用');
      }
      throw error;
    }
    return serializeProject(getProjectById(this.db, projectId), this.db);
  }

  _applyTierChanges(project, rawTiers, now) {
    const existingRows = this.db
      .prepare('SELECT * FROM project_tiers WHERE project_id = ? ORDER BY sort_order ASC, id ASC')
      .all(project.id);
    const existing = new Map(existingRows.map((row) => [row.id, row]));
    const incoming = validateTierList(rawTiers, { allowIds: true });
    const incomingIds = new Set(incoming.filter((tier) => tier.id).map((tier) => tier.id));
    for (const tier of incoming) {
      if (!tier.id) continue;
      const old = existing.get(tier.id);
      if (!old) throw validationError('tiers', `档位不存在或不属于该项目：${tier.id}`);
      if (tier.limitCount !== null && tier.limitCount < Number(old.claimed)) {
        throw conflict(
          'TIER_LIMIT_BELOW_CLAIMED',
          `档位「${old.title}」的名额不能低于已认领数量 ${old.claimed}`,
        );
      }
    }
    // Do not delete tiers with supporters or historical orders.
    for (const old of existingRows) {
      if (incomingIds.has(old.id)) continue;
      const orders = Number(
        this.db.prepare('SELECT COUNT(*) AS count FROM orders WHERE tier_id = ?').get(old.id).count,
      );
      if (Number(old.claimed) > 0 || orders > 0) {
        throw conflict(
          'TIER_IN_USE',
          `档位「${old.title}」已有支持记录，不能删除；请保留该档位或将其名额设为不限`,
        );
      }
      this.db.prepare('DELETE FROM project_tiers WHERE id = ? AND project_id = ?').run(old.id, project.id);
    }
    incoming.forEach((tier, index) => {
      if (tier.id) {
        this.db
          .prepare(
            `UPDATE project_tiers SET
               title = ?, description = ?, price = ?, limit_count = ?, estimated_delivery = ?,
               perks_json = ?, popular = ?, sort_order = ?, updated_at = ?
             WHERE id = ? AND project_id = ?`,
          )
          .run(
            tier.title,
            tier.description,
            tier.price,
            tier.limitCount,
            tier.estimatedDelivery,
            JSON.stringify(tier.perks),
            tier.popular ? 1 : 0,
            index,
            now,
            tier.id,
            project.id,
          );
      } else {
        this.db
          .prepare(
            `INSERT INTO project_tiers
              (id, project_id, title, description, price, limit_count, claimed,
               estimated_delivery, perks_json, popular, sort_order, created_at, updated_at)
             VALUES (?, ?, ?, ?, ?, ?, 0, ?, ?, ?, ?, ?, ?)`,
          )
          .run(
            newId('tier'),
            project.id,
            tier.title,
            tier.description,
            tier.price,
            tier.limitCount,
            tier.estimatedDelivery,
            JSON.stringify(tier.perks),
            tier.popular ? 1 : 0,
            index,
            now,
            now,
          );
      }
    });
  }

  updateProject(user, projectId, body) {
    rejectUnknown(body, UPDATE_FIELDS);
    if (Object.keys(body).length === 0) {
      throw new AppError('VALIDATION_ERROR', 400, '至少提供一个要修改的字段', { field: 'body' });
    }
    const project = requireOwnedProject(this.db, projectId, user.id);
    const now = this.now();
    const updates = {};
    if (hasOwn(body, 'title')) {
      updates.title = stringField(body, 'title', { required: true, min: 2, max: 24 });
    }
    if (hasOwn(body, 'tagline')) {
      updates.tagline = stringField(body, 'tagline', { required: true, min: 6, max: 36 });
    }
    if (hasOwn(body, 'synopsis')) {
      updates.synopsis = stringField(body, 'synopsis', { required: true, min: 30, max: 1200 });
    }
    if (hasOwn(body, 'genre')) updates.genre = enumField(body, 'genre', GENRES, { required: true });
    if (hasOwn(body, 'genres')) {
      updates.genres_json = JSON.stringify(
        [...new Set(
          stringArrayField(body, 'genres', {
            required: true,
            minItems: 1,
            maxItems: 4,
            minItem: 1,
            maxItem: 16,
          }),
        )],
      );
    }
    if (hasOwn(body, 'cover')) {
      updates.cover = stringField(body, 'cover', { required: true, min: 1, max: 200 });
    }
    if (hasOwn(body, 'goal')) {
      const goal = integerField(body, 'goal', { required: true, min: 3000, max: 5000000 });
      if (goal < Number(project.raised)) {
        throw conflict('GOAL_BELOW_RAISED', '众筹目标不能低于已经筹得的金额');
      }
      updates.goal = goal;
    }
    if (hasOwn(body, 'endAt')) {
      const endAt = dateField(body, 'endAt', { required: true });
      if (Date.parse(endAt) <= Date.now()) {
        throw validationError('endAt', 'endAt 必须是未来的时间');
      }
      updates.end_at = endAt;
    }
    if (hasOwn(body, 'status')) {
      updates.status = enumField(body, 'status', PROJECT_STATUSES, { required: true });
    }
    if (hasOwn(body, 'episodeCount')) {
      updates.episode_count = integerField(body, 'episodeCount', {
        required: true,
        min: 1,
        max: 100,
      });
    }
    if (hasOwn(body, 'duration')) {
      updates.duration = stringField(body, 'duration', { required: true, min: 1, max: 40 });
    }
    if (hasOwn(body, 'tools')) {
      updates.tools_json = JSON.stringify(
        stringArrayField(body, 'tools', { required: true, maxItems: 12, minItem: 1, maxItem: 30 }),
      );
    }
    if (hasOwn(body, 'creatorNote')) {
      updates.creator_note = stringField(body, 'creatorNote', {
        required: true,
        min: 0,
        max: 500,
      });
    }
    if (hasOwn(body, 'highlights')) {
      updates.highlights_json = JSON.stringify(normalizeHighlights(body.highlights));
    }
    if (hasOwn(body, 'milestones')) {
      updates.milestones_json = JSON.stringify(normalizeMilestones(body.milestones));
    }
    const hasTiers = hasOwn(body, 'tiers');
    withTransaction(this.db, () => {
      if (hasTiers) this._applyTierChanges(project, body.tiers, now);
      const set = Object.keys(updates).map((column) => `${column} = ?`);
      set.push('updated_at = ?');
      this.db
        .prepare(`UPDATE projects SET ${set.join(', ')} WHERE id = ?`)
        .run(...Object.values(updates), now, projectId);
    });
    return serializeProject(getProjectById(this.db, projectId), this.db);
  }

  submitProject(user, projectId) {
    return withTransaction(this.db, () => {
      const project = requireOwnedProject(this.db, projectId, user.id);
      if (project.review_status !== 'rejected') {
        throw conflict('PROJECT_NOT_SUBMITTABLE', 409, '只有审核未通过的项目可以重新提交');
      }
      const now = this.now();
      this.db
        .prepare(
          `UPDATE projects SET review_status = 'pending', review_note = NULL, updated_at = ?
           WHERE id = ?`,
        )
        .run(now, projectId);
      this.audit.write({
        actorId: user.id,
        action: 'project.resubmit',
        entityType: 'project',
        entityId: projectId,
        detail: { from: 'rejected', to: 'pending' },
      });
      return serializeProject(getProjectById(this.db, projectId), this.db);
    });
  }

  // ------------------------------------------------------------------
  // Support / orders
  // ------------------------------------------------------------------

  _newOrderNo(now) {
    const day = now.slice(0, 10).replace(/-/g, '');
    for (let i = 0; i < 8; i += 1) {
      const suffix = newId('o').split('_')[1].slice(0, 10).toUpperCase();
      const orderNo = `GM${day}${suffix}`;
      if (!this.db.prepare('SELECT 1 AS ok FROM orders WHERE order_no = ?').get(orderNo)) {
        return orderNo;
      }
    }
    throw new AppError('ORDER_NO_GENERATION_FAILED', 500, '无法生成订单号，请重试');
  }

  supportProject(user, projectId, body) {
    rejectUnknown(body, ['tierId', 'amount', 'message', 'anonymous', 'idempotencyKey']);
    let tierId = null;
    if (hasOwn(body, 'tierId') && body.tierId !== null && body.tierId !== undefined) {
      tierId = stringField(body, 'tierId', { required: true, min: 1, max: 80 });
    }
    const suppliedAmount = hasOwn(body, 'amount') && body.amount !== undefined
      ? integerField(body, 'amount', { required: true, min: 10, max: 200000 })
      : undefined;
    let message = null;
    if (hasOwn(body, 'message') && body.message !== null && body.message !== undefined) {
      if (typeof body.message !== 'string') throw validationError('message', 'message 必须是字符串或 null');
      message = body.message.trim();
      if (message.length > 120) throw validationError('message', 'message 不能超过 120 个字符');
      if (!message) message = null;
    }
    const anonymous = booleanField(body, 'anonymous', { defaultValue: false });
    let idempotencyKey = null;
    if (
      hasOwn(body, 'idempotencyKey') &&
      body.idempotencyKey !== null &&
      body.idempotencyKey !== undefined &&
      body.idempotencyKey !== ''
    ) {
      idempotencyKey = stringField(body, 'idempotencyKey', {
        required: true,
        min: 1,
        max: 100,
        pattern: /^[A-Za-z0-9_.:-]+$/,
        patternMessage: 'idempotencyKey 只能包含字母、数字、下划线、点、冒号和连字符',
      });
    }

    return withTransaction(this.db, () => {
      // A replay must still return the original order even after the campaign
      // has ended or sold out, so this lookup intentionally comes first.
      if (idempotencyKey) {
        const existing = this.db
          .prepare('SELECT * FROM orders WHERE user_id = ? AND idempotency_key = ?')
          .get(user.id, idempotencyKey);
        if (existing) {
          // A key identifies exactly one purchase. Returning the old order for
          // a request that names another project, tier or amount would make a
          // client believe the second purchase succeeded while it was never
          // charged or recorded. Only a true replay returns the snapshot.
          const sameProject = existing.project_id === projectId;
          const sameTier = (existing.tier_id ?? null) === (tierId ?? null);
          const sameAmount = suppliedAmount === undefined || suppliedAmount === Number(existing.amount);
          if (!sameProject || !sameTier || !sameAmount) {
            throw conflict(
              'IDEMPOTENCY_KEY_REUSED',
              '该 idempotencyKey 已用于另一笔支持（项目、档位或金额不一致），请为新支持生成新的 key',
            );
          }
          return { order: serializeOrder(existing, this.db), duplicate: true, reachedGoal: false };
        }
      }

      const now = this.now();
      const project = getProjectById(this.db, projectId);
      if (!project) throw new AppError('PROJECT_NOT_FOUND', 404, '项目不存在');
      if (project.review_status !== 'approved') {
        throw conflict('PROJECT_NOT_AVAILABLE', 409, '项目尚未通过审核，暂不能支持');
      }
      if (project.status !== 'crowdfunding') {
        throw conflict('PROJECT_NOT_CROWDFUNDING', 409, '项目当前不在众筹阶段');
      }
      if (Date.parse(project.end_at) <= Date.parse(now)) {
        throw conflict('PROJECT_ENDED', 409, '众筹已结束，无法继续支持');
      }
      if (project.creator_id === user.id) {
        // Self-support would let a creator inflate raised/supporters/claimed
        // and manufacture social proof without any external backer.
        throw new AppError('CANNOT_SUPPORT_OWN_PROJECT', 403, '不能支持自己发起的项目');
      }

      let amount;
      let tier = null;
      let tierTitle;
      let estimatedDelivery;
      let perksJson;
      if (tierId) {
        tier = this.db
          .prepare('SELECT * FROM project_tiers WHERE id = ? AND project_id = ?')
          .get(tierId, projectId);
        if (!tier) throw new AppError('TIER_NOT_FOUND', 404, '支持档位不存在');
        if (suppliedAmount !== undefined && suppliedAmount !== tier.price) {
          throw new AppError('AMOUNT_MISMATCH', 400, '档位支持金额必须等于档位价格', {
            field: 'amount',
          });
        }
        if (tier.limit_count !== null && Number(tier.claimed) >= Number(tier.limit_count)) {
          throw conflict('TIER_SOLD_OUT', 409, '该档位名额已满');
        }
        amount = Number(tier.price);
        tierTitle = tier.title;
        estimatedDelivery = tier.estimated_delivery;
        perksJson = tier.perks_json;
      } else {
        if (suppliedAmount === undefined) {
          throw validationError('amount', '自定义支持必须提供 10..200000 的 amount');
        }
        amount = suppliedAmount;
        tierTitle = '自定义支持';
        estimatedDelivery = null;
        perksJson = '[]';
      }

      const orderNo = this._newOrderNo(now);
      const payment = this.payments.charge({
        orderNo,
        amount,
        userId: user.id,
        projectId,
        idempotencyKey,
      });
      if (!payment || payment.success !== true) {
        throw new AppError('PAYMENT_FAILED', 502, '支付未成功，请稍后重试');
      }

      if (tier) {
        const claimed = this.db
          .prepare(
            `UPDATE project_tiers SET claimed = claimed + 1, updated_at = ?
             WHERE id = ? AND project_id = ? AND (limit_count IS NULL OR claimed < limit_count)`,
          )
          .run(now, tier.id, projectId);
        if (Number(claimed.changes) !== 1) throw conflict('TIER_SOLD_OUT', 409, '该档位名额已满');
      }
      const updatedProject = this.db
        .prepare(
          `UPDATE projects SET raised = raised + ?, supporters = supporters + 1, updated_at = ?
           WHERE id = ? AND review_status = 'approved' AND status = 'crowdfunding'
             AND deleted_at IS NULL AND end_at > ?`,
        )
        .run(amount, now, projectId, now);
      if (Number(updatedProject.changes) !== 1) {
        throw conflict('PROJECT_NOT_AVAILABLE', 409, '项目状态已变化，请刷新后重试');
      }

      const oldRaised = Number(project.raised);
      const reachedGoal = oldRaised < Number(project.goal) && oldRaised + amount >= Number(project.goal);
      const orderId = newId('ord');
      this.db
        .prepare(
          `INSERT INTO orders
            (id, order_no, user_id, project_id, tier_id, tier_title, amount, message,
             anonymous, status, estimated_delivery, perks_json, idempotency_key,
             created_at, paid_at, payment_provider, payment_ref)
           VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'paid', ?, ?, ?, ?, ?, ?, ?)`,
        )
        .run(
          orderId,
          orderNo,
          user.id,
          projectId,
          tier ? tier.id : null,
          tierTitle,
          amount,
          message,
          anonymous ? 1 : 0,
          estimatedDelivery,
          perksJson,
          idempotencyKey,
          now,
          now,
          this.payments.name,
          payment.reference || null,
        );
      this.notifications.create(
        {
          userId: user.id,
          type: NOTIFICATION.SUPPORT,
          title: `感谢支持《${project.title}》`,
          body: `你已支持 ¥${amount}，订单 ${orderNo}。`,
          projectId,
        },
        now,
      );
      return {
        order: serializeOrder(this.db.prepare('SELECT * FROM orders WHERE id = ?').get(orderId), this.db),
        duplicate: false,
        reachedGoal,
      };
    });
  }

  listMyOrders(userId, query = new URLSearchParams()) {
    const { page, limit, offset } = parsePagination(query, { defaultLimit: 20, maxLimit: 100 });
    const total = Number(
      this.db.prepare('SELECT COUNT(*) AS count FROM orders WHERE user_id = ?').get(userId).count,
    );
    const rows = this.db
      .prepare(
        `SELECT * FROM orders WHERE user_id = ?
         ORDER BY created_at DESC, rowid DESC LIMIT ? OFFSET ?`,
      )
      .all(userId, limit, offset);
    return {
      items: rows.map((row) => serializeOrder(row, this.db)),
      pagination: pageMeta(page, limit, total),
    };
  }

  // ------------------------------------------------------------------
  // Comments / replies / likes
  // ------------------------------------------------------------------

  _commentDto(row, viewer = null) {
    const likeCount = Number(
      this.db.prepare('SELECT COUNT(*) AS count FROM comment_likes WHERE comment_id = ?').get(row.id).count,
    );
    const likedByMe = viewer
      ? Boolean(
          this.db
            .prepare('SELECT 1 AS ok FROM comment_likes WHERE comment_id = ? AND user_id = ?')
            .get(row.id, viewer.id),
        )
      : false;
    const isSupporter = Boolean(
      this.db
        .prepare(
          "SELECT 1 AS ok FROM orders WHERE user_id = ? AND project_id = ? AND status = 'paid' LIMIT 1",
        )
        .get(row.user_id, row.project_id),
    );
    return {
      id: row.id,
      projectId: row.project_id,
      content: row.content,
      createdAt: row.created_at,
      author: commentAuthor(this.db, row.user_id),
      likeCount,
      likedByMe,
      isSupporter,
    };
  }

  _replyDto(row) {
    return {
      id: row.id,
      parentCommentId: row.parent_comment_id,
      projectId: row.project_id,
      content: row.content,
      createdAt: row.created_at,
      author: commentAuthor(this.db, row.user_id),
    };
  }

  listComments(projectSlug, viewer = null) {
    const project = requireVisibleProject(this.db, projectSlug, viewer, { bySlug: true });
    const rows = this.db
      .prepare(
        `SELECT * FROM comments WHERE project_id = ? AND deleted_at IS NULL
         ORDER BY created_at DESC, rowid DESC`,
      )
      .all(project.id);
    const items = rows.map((row) => ({
      ...this._commentDto(row, viewer),
      replies: this.db
        .prepare(
          `SELECT * FROM replies WHERE parent_comment_id = ? AND deleted_at IS NULL
           ORDER BY created_at ASC, rowid ASC`,
        )
        .all(row.id)
        .map((reply) => this._replyDto(reply)),
    }));
    return { items, total: items.length };
  }

  createComment(user, projectId, body) {
    rejectUnknown(body, ['content']);
    const content = stringField(body, 'content', { required: true, min: 2, max: 280 });
    const project = requireVisibleProject(this.db, projectId, user);
    this.moderation.assertAllowed({
      text: content,
      userId: user.id,
      projectId,
      contentType: 'comment',
    });
    const id = newId('cmt');
    const now = this.now();
    this.db
      .prepare(
        `INSERT INTO comments (id, project_id, user_id, content, created_at, deleted_at)
         VALUES (?, ?, ?, ?, ?, NULL)`,
      )
      .run(id, project.id, user.id, content, now);
    return {
      comment: this._commentDto(
        this.db.prepare('SELECT * FROM comments WHERE id = ?').get(id),
        user,
      ),
    };
  }

  toggleCommentLike(user, commentId) {
    return withTransaction(this.db, () => {
      const comment = this.db.prepare('SELECT * FROM comments WHERE id = ?').get(commentId);
      if (!comment || comment.deleted_at) {
        throw new AppError('COMMENT_NOT_FOUND', 404, '留言不存在');
      }
      requireVisibleProject(this.db, comment.project_id, user);
      const existing = this.db
        .prepare('SELECT 1 AS ok FROM comment_likes WHERE comment_id = ? AND user_id = ?')
        .get(commentId, user.id);
      let liked;
      if (existing) {
        this.db
          .prepare('DELETE FROM comment_likes WHERE comment_id = ? AND user_id = ?')
          .run(commentId, user.id);
        liked = false;
      } else {
        this.db
          .prepare(
            'INSERT INTO comment_likes (comment_id, user_id, created_at) VALUES (?, ?, ?)',
          )
          .run(commentId, user.id, this.now());
        liked = true;
      }
      const likeCount = Number(
        this.db.prepare('SELECT COUNT(*) AS count FROM comment_likes WHERE comment_id = ?').get(commentId).count,
      );
      return { commentId, liked, likeCount };
    });
  }

  createReply(user, commentId, body) {
    rejectUnknown(body, ['content']);
    const content = stringField(body, 'content', { required: true, min: 2, max: 280 });
    const parent = this.db.prepare('SELECT * FROM comments WHERE id = ?').get(commentId);
    if (!parent || parent.deleted_at) {
      throw new AppError('COMMENT_NOT_FOUND', 404, '留言不存在');
    }
    const project = requireVisibleProject(this.db, parent.project_id, user);
    // Moderation queues the rejected content, then throws. Run it outside the
    // reply transaction so the queue row is not rolled back with the error.
    this.moderation.assertAllowed({
      text: content,
      userId: user.id,
      projectId: project.id,
      contentType: 'reply',
    });
    return withTransaction(this.db, () => {
      const id = newId('rpl');
      const now = this.now();
      this.db
        .prepare(
          `INSERT INTO replies
            (id, parent_comment_id, project_id, user_id, content, created_at, deleted_at)
           VALUES (?, ?, ?, ?, ?, ?, NULL)`,
        )
        .run(id, commentId, project.id, user.id, content, now);
      if (parent.user_id !== user.id) {
        this.notifications.create(
          {
            userId: parent.user_id,
            type: NOTIFICATION.REPLY,
            title: '有人回复了你的留言',
            body: `${user.nickname}：${content.slice(0, 80)}`,
            projectId: project.id,
          },
          now,
        );
      }
      return {
        reply: this._replyDto(this.db.prepare('SELECT * FROM replies WHERE id = ?').get(id)),
      };
    });
  }

  // ------------------------------------------------------------------
  // Updates / milestones / shipping
  // ------------------------------------------------------------------

  addProjectUpdate(user, projectId, body) {
    rejectUnknown(body, UPDATE_FIELDS_ALLOWED);
    const title = stringField(body, 'title', { required: true, min: 2, max: 40 });
    const content = stringField(body, 'content', { required: true, min: 2, max: 1000 });
    const pinned = booleanField(body, 'pinned', { defaultValue: false });
    requireOwnedProject(this.db, projectId, user.id);
    // Persist a manual-review queue row even though this request is rejected,
    // hence this call intentionally precedes the write transaction.
    this.moderation.assertAllowed({
      text: `${title}\n${content}`,
      userId: user.id,
      projectId,
      contentType: 'project_update',
    });
    return withTransaction(this.db, () => {
      const project = requireOwnedProject(this.db, projectId, user.id);
      const updates = parseJsonArray(project.updates_json);
      if (updates.length >= MAX_PROJECT_UPDATES) {
        throw conflict('UPDATE_LIMIT_REACHED', `每个项目最多保留 ${MAX_PROJECT_UPDATES} 条动态`);
      }
      const now = this.now();
      const update = {
        id: newId('upd'),
        title,
        content,
        createdAt: now,
        likes: 0,
        pinned,
      };
      updates.push(update);
      this.db
        .prepare('UPDATE projects SET updates_json = ?, updated_at = ? WHERE id = ?')
        .run(JSON.stringify(updates), now, projectId);
      const notified = this.notifications.broadcastToProject(projectId, {
        type: NOTIFICATION.UPDATE,
        title: `《${project.title}》有新动态`,
        body: title,
        createdAt: now,
      });
      return { update, notified };
    });
  }

  toggleMilestone(user, projectId, milestoneId, body = {}) {
    rejectUnknown(body, ['done']);
    const requestedDone = hasOwn(body, 'done')
      ? booleanField(body, 'done', { required: true })
      : null;
    return withTransaction(this.db, () => {
      const project = requireOwnedProject(this.db, projectId, user.id);
      const milestones = parseJsonArray(project.milestones_json);
      const index = milestones.findIndex((item) => item.id === milestoneId);
      if (index < 0) throw new AppError('MILESTONE_NOT_FOUND', 404, '里程碑不存在');
      milestones[index] = {
        ...milestones[index],
        done: requestedDone === null ? !milestones[index].done : requestedDone,
      };
      this.db
        .prepare('UPDATE projects SET milestones_json = ?, updated_at = ? WHERE id = ?')
        .run(JSON.stringify(milestones), this.now(), projectId);
      return { milestone: milestones[index], milestones };
    });
  }

  sendShippingNotices(user, projectId, body = {}) {
    rejectUnknown(body, ['message']);
    let message = stringField(body, 'message', { min: 0, max: 200, defaultValue: '' });
    if (!message) message = '您的支持项目有了新的回报发放进展，请留意后续通知。';
    requireOwnedProject(this.db, projectId, user.id);
    this.moderation.assertAllowed({
      text: message,
      userId: user.id,
      projectId,
      contentType: 'shipping_notice',
    });
    return withTransaction(this.db, () => {
      const project = requireOwnedProject(this.db, projectId, user.id);
      const recipients = this.db
        .prepare(
          `SELECT DISTINCT o.user_id FROM orders o JOIN users u ON u.id = o.user_id
           WHERE o.project_id = ? AND o.status = 'paid' AND u.status = 'active'`,
        )
        .all(projectId);
      const now = this.now();
      for (const recipient of recipients) {
        this.notifications.create(
          {
            userId: recipient.user_id,
            type: NOTIFICATION.SHIPPING,
            title: `《${project.title}》发货提醒`,
            body: message,
            projectId,
          },
          now,
        );
      }
      return { notified: recipients.length };
    });
  }

  // ------------------------------------------------------------------
  // Reports / analytics
  // ------------------------------------------------------------------

  createReport(user, projectId, body) {
    rejectUnknown(body, ['reason', 'detail']);
    const reason = stringField(body, 'reason', { required: true, min: 1, max: 24 });
    const detail = stringField(body, 'detail', { min: 0, max: 200, defaultValue: '' });
    requireVisibleProject(this.db, projectId, user);
    const id = newId('rep');
    const now = this.now();
    this.db
      .prepare(
        `INSERT INTO reports
          (id, project_id, reporter_id, reason, detail, status, created_at)
         VALUES (?, ?, ?, ?, ?, 'pending', ?)`,
      )
      .run(id, projectId, user.id, reason, detail, now);
    return { report: serializeReport(this.db.prepare('SELECT * FROM reports WHERE id = ?').get(id), this.db) };
  }

  getAnalytics(user, projectId) {
    const project = getProjectById(this.db, projectId);
    if (!project) throw new AppError('PROJECT_NOT_FOUND', 404, '项目不存在');
    if (project.creator_id !== user.id && user.role !== 'admin') {
      throw new AppError('FORBIDDEN', 403, '只有项目发起人或管理员可以查看经营数据');
    }
    const orderStats = this.db
      .prepare(
        `SELECT COUNT(*) AS order_count, COALESCE(SUM(amount), 0) AS revenue,
                COUNT(DISTINCT user_id) AS backer_count
         FROM orders WHERE project_id = ? AND status = 'paid'`,
      )
      .get(projectId);
    const perTier = this.db
      .prepare(
        `SELECT t.id, t.title, t.price, t.limit_count, t.claimed, t.sort_order,
                COUNT(CASE WHEN o.status = 'paid' THEN 1 END) AS order_count,
                COALESCE(SUM(CASE WHEN o.status = 'paid' THEN o.amount ELSE 0 END), 0) AS revenue
         FROM project_tiers t
         LEFT JOIN orders o ON o.tier_id = t.id AND o.project_id = t.project_id
         WHERE t.project_id = ?
         GROUP BY t.id
         ORDER BY t.sort_order ASC, t.id ASC`,
      )
      .all(projectId)
      .map((row) => ({
        tierId: row.id,
        title: row.title,
        price: Number(row.price),
        limitCount: row.limit_count === null ? null : Number(row.limit_count),
        claimed: Number(row.claimed),
        orderCount: Number(row.order_count),
        revenue: Number(row.revenue),
      }));
    const custom = this.db
      .prepare(
        `SELECT COUNT(*) AS order_count, COALESCE(SUM(amount), 0) AS revenue
         FROM orders WHERE project_id = ? AND status = 'paid' AND tier_id IS NULL`,
      )
      .get(projectId);
    const comments = Number(
      this.db
        .prepare('SELECT COUNT(*) AS count FROM comments WHERE project_id = ? AND deleted_at IS NULL')
        .get(projectId).count,
    );
    const favorites = Number(
      this.db.prepare('SELECT COUNT(*) AS count FROM favorites WHERE project_id = ?').get(projectId).count,
    );
    const seriesFollowers = Number(
      this.db.prepare('SELECT COUNT(*) AS count FROM series_follows WHERE project_id = ?').get(projectId).count,
    );
    const creatorFollowers = Number(
      this.db.prepare('SELECT COUNT(*) AS count FROM follows WHERE creator_id = ?').get(project.creator_id).count,
    );
    const updates = parseJsonArray(project.updates_json);
    const milestones = parseJsonArray(project.milestones_json);
    const milestonesDone = milestones.filter((item) => item && item.done === true).length;
    const sampleSupporters = this.db
      .prepare(
        `SELECT * FROM orders WHERE project_id = ? AND status = 'paid'
         ORDER BY created_at DESC, rowid DESC LIMIT 10`,
      )
      .all(projectId)
      .map((order) => {
        const buyer = this.db
          .prepare('SELECT id, nickname, avatar_color FROM users WHERE id = ?')
          .get(order.user_id);
        const anonymous = Boolean(order.anonymous);
        return {
          userId: anonymous ? null : buyer ? buyer.id : null,
          displayName: anonymous ? '匿名支持者' : buyer ? buyer.nickname : '幕友',
          avatarColor: anonymous ? '#6F9B6A' : buyer ? buyer.avatar_color : '#6F9B6A',
          anonymous,
          tierTitle: order.tier_title,
          amount: Number(order.amount),
          createdAt: order.created_at,
        };
      });
    const backerCount = Number(orderStats.backer_count);
    return {
      projectId,
      slug: project.slug,
      title: project.title,
      status: project.status,
      reviewStatus: project.review_status,
      raised: Number(project.raised),
      goal: Number(project.goal),
      supporters: Number(project.supporters),
      backerCount,
      backers: backerCount,
      orderCount: Number(orderStats.order_count),
      perTier,
      customAmount: {
        orderCount: Number(custom.order_count),
        revenue: Number(custom.revenue),
      },
      updatesCount: updates.length,
      commentsCount: comments,
      milestonesDone,
      milestonesTotal: milestones.length,
      engagement: {
        updates: updates.length,
        comments,
        milestonesDone,
        milestonesTotal: milestones.length,
        favorites,
        seriesFollowers,
        creatorFollowers,
      },
      sampleSupporters,
      generatedAt: this.now(),
    };
  }
}
