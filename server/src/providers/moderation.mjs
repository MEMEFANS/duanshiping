import { AppError, providerNotConfigured } from '../errors.mjs';
import { newId, nowIso } from '../security.mjs';

export const LOCAL_BLOCKLIST = Object.freeze([
  '代开发票',
  '加微信',
  '加我微信',
  '博彩',
  '赌博',
  '刷单',
  '返利',
  '裸聊',
  '招嫖',
  '卖淫',
  '毒品',
  '冰毒',
  '办假证',
  '色情',
  '成人视频',
  '贷款秒批',
  '高利贷',
  '私彩',
  '外挂',
]);

function compact(text) {
  return String(text || '').toLowerCase().replace(/[\s\u200b-\u200d\ufeff]+/g, '');
}

/**
 * Local provider = deterministic keyword blocklist + a persistent manual-review
 * queue. It is not an AI moderation product and should be replaced before
 * relying on it for production UGC compliance. The external provider is only
 * a reserved configuration name and always fails clearly.
 */
export function createModerationProvider(config, options = {}) {
  const { db, now = nowIso } = options;
  if (config.moderationProvider === 'external') {
    return {
      name: 'external',
      kind: 'external',
      configured: false,
      inspect() {
        throw providerNotConfigured(
          'moderation',
          '外部内容审核适配器尚未实现；请接入审核供应商或将 MODERATION_PROVIDER 设为 local',
        );
      },
      assertAllowed() {
        return this.inspect();
      },
    };
  }

  const terms = LOCAL_BLOCKLIST.map((term) => ({ term, compact: compact(term) }));
  return {
    name: 'local',
    kind: 'local',
    configured: true,
    inspect(text) {
      const haystack = compact(text);
      const hit = terms.find((item) => haystack.includes(item.compact));
      return hit ? { allowed: false, matchedTerm: hit.term } : { allowed: true };
    },
    assertAllowed({ text, userId = null, projectId = null, contentType = 'content' }) {
      const result = this.inspect(text);
      if (result.allowed) return;
      if (!db) {
        throw new AppError('MODERATION_BLOCKED', 422, '内容包含需人工复核的词语，请修改后重试');
      }
      const reviewId = newId('mod');
      const createdAt = now();
      db.prepare(
        `INSERT INTO moderation_queue
          (id, user_id, project_id, content_type, content, matched_term, status, created_at)
         VALUES (?, ?, ?, ?, ?, ?, 'pending', ?)`,
      ).run(
        reviewId,
        userId,
        projectId,
        String(contentType).slice(0, 40),
        String(text).slice(0, 4000),
        result.matchedTerm,
        createdAt,
      );
      throw new AppError('MODERATION_BLOCKED', 422, '内容包含需人工复核的词语，请修改后重试', {
        reviewId,
      });
    },
  };
}
