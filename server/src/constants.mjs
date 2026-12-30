export const AVATAR_COLORS = Object.freeze([
  '#F25A36',
  '#D8A44B',
  '#2E9B8F',
  '#4A78C2',
  '#8A6FD1',
  '#6F9B6A',
]);

export const GENRES = Object.freeze([
  '古风悬疑',
  '科幻治愈',
  '都市轻喜',
  '赛博悬疑',
  '青春奇幻',
  '国风治愈',
  '都市奇谈',
  '奇幻亲情',
  '其他',
]);

export const PROJECT_STATUSES = Object.freeze(['crowdfunding', 'production', 'released']);
export const REVIEW_STATUSES = Object.freeze(['pending', 'approved', 'rejected', 'unpublished']);
export const REPORT_STATUSES = Object.freeze(['pending', 'resolved', 'dismissed']);
export const MODERATION_STATUSES = Object.freeze(['pending', 'approved', 'rejected']);

export const NOTIFICATION = Object.freeze({
  SUPPORT: 'SUPPORT',
  UPDATE: 'UPDATE',
  SHIPPING: 'SHIPPING',
  REVIEW: 'REVIEW',
  REPLY: 'REPLY',
  SYSTEM: 'SYSTEM',
});

export const DEFAULT_ANNOUNCEMENT = '新星漫剧计划进行中：为好故事点亮第一盏灯。';
export const MOCK_OTP_CODE = '123456';
export const OTP_MAX_ATTEMPTS = 5;
export const OTP_PURPOSE_LOGIN = 'login';
export const OTP_PURPOSE_ACCOUNT_DELETE = 'account_delete';

export const BODY_LIMIT_BYTES = 1024 * 1024;
export const WATCH_HISTORY_LIMIT = 24;
export const NOTIFICATION_PAGE_SIZE = 60;
export const MAX_PROJECT_TIERS = 4;
export const MAX_PROJECT_UPDATES = 100;
export const MAX_PROJECT_MILESTONES = 12;
