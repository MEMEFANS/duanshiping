function parseJsonArray(value) {
  if (typeof value !== 'string' || !value) return [];
  try {
    const parsed = JSON.parse(value);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

export function serializeSelfUser(row) {
  if (!row) return null;
  return {
    id: row.id,
    phone: row.phone,
    nickname: row.nickname,
    handle: row.handle,
    avatarColor: row.avatar_color,
    bio: row.bio,
    role: row.role,
    status: row.status,
    phoneVerifiedAt: row.phone_verified_at,
    profileCompleted: Boolean(row.profile_completed),
    createdAt: row.created_at,
    updatedAt: row.updated_at,
    deletedAt: row.deleted_at || null,
  };
}

export function serializeAdminUser(row) {
  if (!row) return null;
  const user = {
    id: row.id,
    phone: row.phone,
    nickname: row.nickname,
    handle: row.handle,
    avatarColor: row.avatar_color,
    bio: row.bio,
    role: row.role,
    status: row.status,
    phoneVerifiedAt: row.phone_verified_at,
    profileCompleted: Boolean(row.profile_completed),
    createdAt: row.created_at,
    updatedAt: row.updated_at,
    deletedAt: row.deleted_at || null,
  };
  if (row.active_session_count !== undefined) {
    user.activeSessionCount = Number(row.active_session_count);
  }
  return user;
}

export function serializePublicUser(row) {
  if (!row) return null;
  return {
    id: row.id,
    nickname: row.nickname,
    handle: row.handle,
    avatarColor: row.avatar_color,
    bio: row.bio,
    createdAt: row.created_at,
  };
}

export function getCreatorBrief(db, userId) {
  const row = db
    .prepare(
      `SELECT u.id, u.nickname, u.handle, u.avatar_color, u.bio,
              COALESCE(cp.studio, '') AS studio,
              COALESCE(cp.specialty, '') AS specialty,
              COALESCE(cp.verified, 0) AS verified,
              (SELECT COUNT(*) FROM follows f WHERE f.creator_id = u.id) AS followers_count
       FROM users u LEFT JOIN creator_profiles cp ON cp.user_id = u.id
       WHERE u.id = ?`,
    )
    .get(userId);
  if (!row) return null;
  return {
    id: row.id,
    nickname: row.nickname,
    handle: row.handle,
    avatarColor: row.avatar_color,
    bio: row.bio,
    studio: row.studio,
    specialty: row.specialty,
    verified: Boolean(row.verified),
    followersCount: Number(row.followers_count),
  };
}

export function serializeTier(row) {
  return {
    id: row.id,
    projectId: row.project_id,
    title: row.title,
    description: row.description,
    price: Number(row.price),
    limitCount: row.limit_count === null ? null : Number(row.limit_count),
    // Alias matching the existing Android RewardTier.limit field.
    limit: row.limit_count === null ? null : Number(row.limit_count),
    claimed: Number(row.claimed),
    estimatedDelivery: row.estimated_delivery,
    perks: parseJsonArray(row.perks_json),
    popular: Boolean(row.popular),
    sortOrder: Number(row.sort_order),
  };
}

export function getProjectTiers(db, projectId) {
  return db
    .prepare('SELECT * FROM project_tiers WHERE project_id = ? ORDER BY sort_order ASC, id ASC')
    .all(projectId)
    .map(serializeTier);
}

export function serializeProjectSummary(row, db) {
  return {
    id: row.id,
    slug: row.slug,
    creatorId: row.creator_id,
    title: row.title,
    tagline: row.tagline,
    genre: row.genre,
    genres: parseJsonArray(row.genres_json),
    cover: row.cover,
    goal: Number(row.goal),
    raised: Number(row.raised),
    supporters: Number(row.supporters),
    endAt: row.end_at,
    status: row.status,
    reviewStatus: row.review_status,
    reviewNote: row.review_note || null,
    episodeCount: Number(row.episode_count),
    duration: row.duration,
    createdAt: row.created_at,
    updatedAt: row.updated_at,
    publishedAt: row.published_at,
    creator: getCreatorBrief(db, row.creator_id),
  };
}

export function serializeProject(row, db) {
  return {
    ...serializeProjectSummary(row, db),
    synopsis: row.synopsis,
    tools: parseJsonArray(row.tools_json),
    creatorNote: row.creator_note,
    highlights: parseJsonArray(row.highlights_json),
    milestones: parseJsonArray(row.milestones_json),
    updates: parseJsonArray(row.updates_json),
    tiers: getProjectTiers(db, row.id),
  };
}

export function serializeOrder(row, db) {
  const project = db
    .prepare('SELECT id, slug, title, cover, creator_id FROM projects WHERE id = ?')
    .get(row.project_id);
  return {
    id: row.id,
    orderNo: row.order_no,
    userId: row.user_id,
    projectId: row.project_id,
    project: project
      ? { id: project.id, slug: project.slug, title: project.title, cover: project.cover }
      : null,
    tierId: row.tier_id,
    tierTitle: row.tier_title,
    amount: Number(row.amount),
    message: row.message,
    anonymous: Boolean(row.anonymous),
    status: row.status,
    estimatedDelivery: row.estimated_delivery,
    perks: parseJsonArray(row.perks_json),
    idempotencyKey: row.idempotency_key,
    paymentProvider: row.payment_provider,
    paymentRef: row.payment_ref,
    createdAt: row.created_at,
    paidAt: row.paid_at,
  };
}

export function serializeNotification(row) {
  return {
    id: row.id,
    type: row.type,
    title: row.title,
    body: row.body,
    createdAt: row.created_at,
    readAt: row.read_at,
    read: Boolean(row.read_at),
    projectId: row.project_id,
  };
}

export function serializeReport(row, db) {
  const project = db
    .prepare('SELECT id, slug, title FROM projects WHERE id = ?')
    .get(row.project_id);
  const reporter = row.reporter_id
    ? db.prepare('SELECT id, nickname FROM users WHERE id = ?').get(row.reporter_id)
    : null;
  const handler = row.handled_by
    ? db.prepare('SELECT id, nickname FROM users WHERE id = ?').get(row.handled_by)
    : null;
  return {
    id: row.id,
    projectId: row.project_id,
    project: project || null,
    reporterId: row.reporter_id,
    reporter: reporter || null,
    reason: row.reason,
    detail: row.detail,
    status: row.status,
    createdAt: row.created_at,
    handledBy: row.handled_by,
    handler: handler || null,
    handledAt: row.handled_at,
  };
}

export function serializeModerationItem(row) {
  return {
    id: row.id,
    userId: row.user_id,
    projectId: row.project_id,
    contentType: row.content_type,
    content: row.content,
    matchedTerm: row.matched_term,
    status: row.status,
    createdAt: row.created_at,
    resolvedBy: row.resolved_by,
    resolvedAt: row.resolved_at,
  };
}
