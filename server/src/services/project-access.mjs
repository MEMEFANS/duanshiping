import { AppError } from '../errors.mjs';

export function getProjectById(db, id, { includeDeleted = false } = {}) {
  if (typeof id !== 'string' || !id) return null;
  const row = db.prepare('SELECT * FROM projects WHERE id = ?').get(id);
  if (!row || (!includeDeleted && row.deleted_at)) return null;
  return row;
}

export function getProjectBySlug(db, slug, { includeDeleted = false } = {}) {
  if (typeof slug !== 'string' || !slug) return null;
  const row = db.prepare('SELECT * FROM projects WHERE slug = ?').get(slug);
  if (!row || (!includeDeleted && row.deleted_at)) return null;
  return row;
}

export function canViewProject(project, user) {
  if (!project || project.deleted_at) return false;
  if (project.review_status === 'approved') return true;
  if (!user) return false;
  return user.role === 'admin' || user.id === project.creator_id;
}

/** Return a visible project or a deliberately indistinguishable 404. */
export function requireVisibleProject(db, identifier, user, { bySlug = false } = {}) {
  const project = bySlug
    ? getProjectBySlug(db, identifier)
    : getProjectById(db, identifier);
  if (!project || !canViewProject(project, user)) {
    throw new AppError('PROJECT_NOT_FOUND', 404, '项目不存在或尚未公开');
  }
  return project;
}

export function requireOwnedProject(db, projectId, userId) {
  const project = getProjectById(db, projectId);
  if (!project) throw new AppError('PROJECT_NOT_FOUND', 404, '项目不存在');
  if (project.creator_id !== userId) {
    throw new AppError('FORBIDDEN', 403, '只有项目发起人可以执行此操作');
  }
  return project;
}
