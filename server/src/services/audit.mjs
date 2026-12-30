import { newId, nowIso } from '../security.mjs';

export class AuditService {
  constructor({ db, now = nowIso }) {
    this.db = db;
    this.now = now;
  }

  write({ actorId = null, action, entityType, entityId = null, detail = {} }) {
    const id = newId('aud');
    this.db
      .prepare(
        `INSERT INTO audit_logs
          (id, actor_id, action, entity_type, entity_id, detail_json, created_at)
         VALUES (?, ?, ?, ?, ?, ?, ?)`,
      )
      .run(
        id,
        actorId,
        action,
        entityType,
        entityId === null || entityId === undefined ? null : String(entityId),
        JSON.stringify(detail ?? {}),
        this.now(),
      );
    return id;
  }

  list({ page, limit, offset }) {
    const total = Number(this.db.prepare('SELECT COUNT(*) AS count FROM audit_logs').get().count);
    const rows = this.db
      .prepare(
        `SELECT a.*, u.nickname AS actor_nickname
         FROM audit_logs a LEFT JOIN users u ON u.id = a.actor_id
         ORDER BY a.created_at DESC, a.rowid DESC LIMIT ? OFFSET ?`,
      )
      .all(limit, offset);
    const items = rows.map((row) => {
      let detail = {};
      try {
        detail = JSON.parse(row.detail_json);
      } catch {
        detail = {};
      }
      return {
        id: row.id,
        actorId: row.actor_id,
        actorName: row.actor_nickname || null,
        action: row.action,
        entityType: row.entity_type,
        entityId: row.entity_id,
        detail,
        createdAt: row.created_at,
      };
    });
    return { items, total };
  }
}
