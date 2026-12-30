import { NOTIFICATION_PAGE_SIZE } from '../constants.mjs';
import { notFound } from '../errors.mjs';
import { newId, nowIso } from '../security.mjs';
import { serializeNotification } from '../serializers.mjs';

export class NotificationService {
  constructor({ db, now = nowIso }) {
    this.db = db;
    this.now = now;
  }

  create({ userId, type, title, body, projectId = null }, createdAt = this.now()) {
    // A tombstoned account must not keep receiving new notification rows (for
    // example replies to its old comments or project updates matched through
    // its retained paid orders). Deletion removes existing rows; skipping here
    // keeps the deletion complete for future events as well.
    const owner = this.db.prepare('SELECT status FROM users WHERE id = ?').get(userId);
    if (!owner || owner.status === 'deleted') return null;
    const id = newId('ntf');
    this.db
      .prepare(
        `INSERT INTO notifications (id, user_id, type, title, body, created_at, project_id)
         VALUES (?, ?, ?, ?, ?, ?, ?)`,
      )
      .run(id, userId, type, title, body, createdAt, projectId);
    return serializeNotification(
      this.db.prepare('SELECT * FROM notifications WHERE id = ?').get(id),
    );
  }

  list(userId) {
    const items = this.db
      .prepare(
        `SELECT * FROM notifications WHERE user_id = ?
         ORDER BY created_at DESC, rowid DESC LIMIT ?`,
      )
      .all(userId, NOTIFICATION_PAGE_SIZE)
      .map(serializeNotification);
    const unread = this.db
      .prepare('SELECT COUNT(*) AS count FROM notifications WHERE user_id = ? AND read_at IS NULL')
      .get(userId);
    return { items, unreadCount: Number(unread.count) };
  }

  markRead(userId, id) {
    const row = this.db
      .prepare('SELECT * FROM notifications WHERE id = ? AND user_id = ?')
      .get(id, userId);
    if (!row) throw notFound('NOTIFICATION_NOT_FOUND', '通知不存在');
    if (!row.read_at) {
      this.db
        .prepare('UPDATE notifications SET read_at = ? WHERE id = ? AND user_id = ?')
        .run(this.now(), id, userId);
    }
    return serializeNotification(
      this.db.prepare('SELECT * FROM notifications WHERE id = ?').get(id),
    );
  }

  markAllRead(userId) {
    const result = this.db
      .prepare(
        'UPDATE notifications SET read_at = ? WHERE user_id = ? AND read_at IS NULL',
      )
      .run(this.now(), userId);
    return { updated: Number(result.changes) };
  }

  /**
   * Users interested in a project: favorited, ordered (paid), or followed the
   * series. Returns the number of notification rows created.
   */
  broadcastToProject(projectId, { type, title, body, createdAt = this.now() }) {
    const recipients = this.db
      .prepare(
        `SELECT user_id FROM favorites WHERE project_id = ?
         UNION
         SELECT user_id FROM orders WHERE project_id = ? AND status = 'paid'
         UNION
         SELECT user_id FROM series_follows WHERE project_id = ?`,
      )
      .all(projectId, projectId, projectId);
    let created = 0;
    for (const recipient of recipients) {
      const notification = this.create(
        { userId: recipient.user_id, type, title, body, projectId },
        createdAt,
      );
      if (notification) created += 1;
    }
    return created;
  }
}
