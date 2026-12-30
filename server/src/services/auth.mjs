import {
  MOCK_OTP_CODE,
  OTP_MAX_ATTEMPTS,
  OTP_PURPOSE_ACCOUNT_DELETE,
  OTP_PURPOSE_LOGIN,
} from '../constants.mjs';
import { withTransaction } from '../db.mjs';
import { AppError, notFound, providerNotConfigured } from '../errors.mjs';
import {
  constantTimeEqualHex,
  hmacOtp,
  isoAfterDays,
  isoAfterSeconds,
  newId,
  newOpaqueToken,
  nowIso,
  randomNumericCode,
  sha256Hex,
} from '../security.mjs';
import { serializeSelfUser } from '../serializers.mjs';
import { PHONE_RE } from '../validation.mjs';

function cleanDevice(device) {
  return String(device || '').replace(/[\u0000-\u001f\u007f]/g, ' ').trim().slice(0, 200);
}

export class AuthService {
  constructor({ db, config, sms, douyin, now = nowIso }) {
    this.db = db;
    this.config = config;
    this.sms = sms;
    this.douyin = douyin;
    this.now = now;
  }

  assertPhone(phone) {
    if (typeof phone !== 'string' || !PHONE_RE.test(phone.trim())) {
      throw new AppError('VALIDATION_ERROR', 400, '请输入正确的 11 位中国大陆手机号', {
        field: 'phone',
      });
    }
    return phone.trim();
  }

  /**
   * Create and send a one-time code. Rate-limit events and successful sends are
   * persisted. The OTP plaintext is only returned by the non-production mock.
   */
  async requestOtp({ phone, ip = '', purpose = OTP_PURPOSE_LOGIN }) {
    phone = this.assertPhone(phone);
    if (![OTP_PURPOSE_LOGIN, OTP_PURPOSE_ACCOUNT_DELETE].includes(purpose)) {
      throw new AppError('VALIDATION_ERROR', 400, '不支持的验证码用途', { field: 'purpose' });
    }
    if (!this.sms.configured) {
      throw providerNotConfigured(
        'sms',
        '短信服务尚未配置；开发/测试环境可显式使用 SMS_PROVIDER=mock',
      );
    }
    const nowMs = Date.now();
    const now = new Date(nowMs).toISOString();
    const requestIp = String(ip || '').slice(0, 100);

    const cutoff = new Date(
      nowMs - this.config.otpRateWindowSeconds * 1000,
    ).toISOString();
    const code = this.sms.kind === 'mock' ? MOCK_OTP_CODE : randomNumericCode(6);
    const otpId = newId('otp');
    const codeHash = hmacOtp(
      this.config.appSecret,
      phone,
      purpose,
      code,
    );
    const expiresAt = isoAfterSeconds(this.config.otpTtlSeconds, nowMs);
    withTransaction(this.db, () => {
      // Keep rate checks and the send record in one IMMEDIATE transaction so
      // concurrent server processes cannot both pass the same allowance.
      if (this.config.otpResendSeconds > 0) {
        const latest = this.db
          .prepare(
          `SELECT created_at FROM otp_codes
           WHERE phone = ? ORDER BY created_at DESC, rowid DESC LIMIT 1`,
        )
        .get(phone);
        if (latest) {
          const elapsedMs = nowMs - Date.parse(latest.created_at);
          const waitMs = this.config.otpResendSeconds * 1000 - elapsedMs;
          if (waitMs > 0) {
            const retryAfterSeconds = Math.max(1, Math.ceil(waitMs / 1000));
            throw new AppError('OTP_RESEND_TOO_SOON', 429, '验证码发送过于频繁，请稍后再试', {
              retryAfterSeconds,
            });
          }
        }
      }

      const phoneCount = Number(
        this.db
          .prepare(
            `SELECT COUNT(*) AS count FROM otp_rate_events
             WHERE phone = ? AND created_at >= ?`,
          )
          .get(phone, cutoff).count,
      );
      if (phoneCount >= this.config.otpPhoneDailyLimit) {
        const oldest = this.db
          .prepare(
            `SELECT created_at FROM otp_rate_events
             WHERE phone = ? AND created_at >= ? ORDER BY created_at ASC, rowid ASC LIMIT 1`,
          )
          .get(phone, cutoff);
        const retryAfterSeconds = oldest
          ? Math.max(
              1,
              Math.ceil(
                (Date.parse(oldest.created_at) +
                  this.config.otpRateWindowSeconds * 1000 -
                  nowMs) /
                  1000,
              ),
            )
          : this.config.otpRateWindowSeconds;
        throw new AppError('OTP_RATE_LIMITED', 429, '该手机号验证码请求次数已达上限，请稍后再试', {
          scope: 'phone',
          limit: this.config.otpPhoneDailyLimit,
          windowSeconds: this.config.otpRateWindowSeconds,
          retryAfterSeconds,
        });
      }
      const ipCount = Number(
        this.db
          .prepare(
            `SELECT COUNT(*) AS count FROM otp_rate_events
             WHERE ip = ? AND created_at >= ?`,
          )
          .get(requestIp, cutoff).count,
      );
      if (ipCount >= this.config.otpIpDailyLimit) {
        throw new AppError('OTP_RATE_LIMITED', 429, '当前网络验证码请求次数已达上限，请稍后再试', {
          scope: 'ip',
          limit: this.config.otpIpDailyLimit,
          windowSeconds: this.config.otpRateWindowSeconds,
          retryAfterSeconds: this.config.otpRateWindowSeconds,
        });
      }

      // Cooldown and daily counters are shared across purposes. Only the newest
      // live code for a phone (of any purpose) may be verified.
      this.db
        .prepare(
          `UPDATE otp_codes SET consumed_at = ?
           WHERE phone = ? AND consumed_at IS NULL`,
        )
        .run(now, phone);
      this.db
        .prepare(
          `INSERT INTO otp_codes
            (id, phone, code_hash, expires_at, attempts, consumed_at, created_at, purpose, request_ip)
           VALUES (?, ?, ?, ?, 0, NULL, ?, ?, ?)`,
        )
        .run(otpId, phone, codeHash, expiresAt, now, purpose, requestIp);
      this.db
        .prepare('INSERT INTO otp_rate_events (phone, ip, created_at) VALUES (?, ?, ?)')
        .run(phone, requestIp, now);
    });

    let delivery;
    try {
      delivery = await this.sms.sendCode({
        phone,
        code,
        purpose,
        expiresInSeconds: this.config.otpTtlSeconds,
      });
    } catch (error) {
      // A failed delivery must not leave a usable code behind.
      this.db
        .prepare('UPDATE otp_codes SET consumed_at = ? WHERE id = ? AND consumed_at IS NULL')
        .run(new Date().toISOString(), otpId);
      throw error;
    }

    const result = {
      provider: this.sms.name,
      expiresInSeconds: this.config.otpTtlSeconds,
      resendAfterSeconds: this.config.otpResendSeconds,
      purpose,
    };
    // devCode is emitted only by the explicit non-production mock adapter.
    if (!this.config.isProduction && this.sms.kind === 'mock' && delivery.devCode) {
      result.devCode = String(delivery.devCode);
    }
    return result;
  }

  /**
   * Check a code for a purpose without consuming it. Failed attempts are
   * committed immediately; callers consume a successfully checked challenge
   * inside their own transaction. Shared by login and account deletion.
   */
  checkOtpCode({ phone, purpose, code }) {
    if (typeof code !== 'string' || !/^\d{6}$/.test(code.trim())) {
      throw new AppError('VALIDATION_ERROR', 400, '验证码必须是 6 位数字', { field: 'code' });
    }
    code = code.trim();
    // The read of `attempts`, the max-attempt check, the HMAC comparison and
    // the failed-attempt increment must be one serialized unit. Otherwise two
    // server processes (or two independent SQLite connections) can both read
    // attempts=0 and both test a wrong code, multiplying the number of guesses
    // allowed per challenge. A failed guess is committed by returning a value
    // (not by throwing inside the transaction, which would roll the increment
    // back); the stored error is rethrown just after the transaction commits.
    let failure = null;
    const otp = withTransaction(this.db, () => {
      const row = this.db
        .prepare(
          `SELECT * FROM otp_codes
           WHERE phone = ? AND purpose = ? AND consumed_at IS NULL
           ORDER BY created_at DESC, rowid DESC LIMIT 1`,
        )
        .get(phone, purpose);
      if (!row) throw new AppError('OTP_INVALID', 400, '验证码无效，请重新获取');
      const nowMs = Date.now();
      if (Date.parse(row.expires_at) <= nowMs) {
        throw new AppError('OTP_EXPIRED', 400, '验证码已过期，请重新获取');
      }
      if (Number(row.attempts) >= OTP_MAX_ATTEMPTS) {
        throw new AppError('OTP_TOO_MANY_ATTEMPTS', 429, '验证码尝试次数过多，请重新获取');
      }
      const expected = row.code_hash;
      const actual = hmacOtp(this.config.appSecret, phone, purpose, code);
      if (!constantTimeEqualHex(expected, actual)) {
        const attempts = Number(row.attempts) + 1;
        this.db
          .prepare(
            `UPDATE otp_codes SET attempts = attempts + 1
             WHERE id = ? AND consumed_at IS NULL`,
          )
          .run(row.id);
        failure =
          attempts >= OTP_MAX_ATTEMPTS
            ? new AppError('OTP_TOO_MANY_ATTEMPTS', 429, '验证码尝试次数过多，请重新获取')
            : new AppError('OTP_INVALID', 400, '验证码无效，请重新获取', {
                attemptsRemaining: OTP_MAX_ATTEMPTS - attempts,
              });
        return null;
      }
      return row;
    });
    if (failure) throw failure;
    return otp;
  }

  async verifyOtp({ phone, code, device = '' }) {
    phone = this.assertPhone(phone);
    const otp = this.checkOtpCode({ phone, purpose: OTP_PURPOSE_LOGIN, code });
    const now = new Date().toISOString();
    return withTransaction(this.db, () => {
      const consumed = this.db
        .prepare(
          'UPDATE otp_codes SET consumed_at = ? WHERE id = ? AND consumed_at IS NULL',
        )
        .run(now, otp.id);
      if (Number(consumed.changes) !== 1) {
        throw new AppError('OTP_INVALID', 400, '验证码无效，请重新获取');
      }

      const isAdminPhone = Boolean(this.config.adminPhone && phone === this.config.adminPhone);
      let user = this.db.prepare('SELECT * FROM users WHERE phone = ?').get(phone);
      if (!user) {
        const id = newId('usr');
        this.db
          .prepare(
            `INSERT INTO users
              (id, phone, nickname, handle, avatar_color, bio, role, status,
               phone_verified_at, profile_completed, created_at, updated_at)
             VALUES (?, ?, ?, NULL, '#F25A36', '', ?, 'active', ?, ?, ?, ?)`,
          )
          .run(
            id,
            phone,
            isAdminPhone ? this.config.adminName : `新幕友${phone.slice(-4)}`,
            isAdminPhone ? 'admin' : 'user',
            now,
            isAdminPhone ? 1 : 0,
            now,
            now,
          );
      } else {
        if (user.status !== 'active') {
          throw new AppError('ACCOUNT_DISABLED', 403, '账号已被停用');
        }
        if (isAdminPhone) {
          // Bootstrapping is tied to the verified phone, never to request fields.
          const makeComplete = !Number(user.profile_completed);
          this.db
            .prepare(
              `UPDATE users SET role = 'admin', phone_verified_at = ?, updated_at = ?,
                 nickname = CASE WHEN ? = 1 THEN ? ELSE nickname END,
                 profile_completed = CASE WHEN ? = 1 THEN 1 ELSE profile_completed END
               WHERE id = ?`,
            )
            .run(now, now, makeComplete ? 1 : 0, this.config.adminName, makeComplete ? 1 : 0, user.id);
        } else {
          this.db
            .prepare('UPDATE users SET phone_verified_at = ?, updated_at = ? WHERE id = ?')
            .run(now, now, user.id);
        }
      }
      user = this.db.prepare('SELECT * FROM users WHERE phone = ?').get(phone);
      if (user.status !== 'active') throw new AppError('ACCOUNT_DISABLED', 403, '账号已被停用');
      const issued = this.issueSession(user.id, device, now);
      return {
        token: issued.token,
        sessionId: issued.id,
        user: serializeSelfUser(user),
        needsProfile: !Number(user.profile_completed),
        expiresAt: issued.expiresAt,
      };
    });
  }

  /** Create a session row. The raw token is returned once and only its SHA-256 is stored. */
  issueSession(userId, device = '', createdAt = this.now()) {
    this.db
      .prepare(
        `INSERT OR IGNORE INTO creator_profiles
          (user_id, studio, specialty, verified, followers_count, completed_count, updated_at)
         VALUES (?, '', '', 0, 0, 0, ?)`,
      )
      .run(userId, createdAt);
    const id = newId('ses');
    const token = newOpaqueToken(32);
    const expiresAt = isoAfterDays(this.config.sessionTtlDays, Date.parse(createdAt));
    this.db
      .prepare(
        `INSERT INTO sessions
          (id, user_id, token_hash, expires_at, revoked_at, created_at, last_seen_at, device)
         VALUES (?, ?, ?, ?, NULL, ?, ?, ?)`,
      )
      .run(id, userId, sha256Hex(token), expiresAt, createdAt, createdAt, cleanDevice(device));
    return { id, token, expiresAt };
  }

  /** Resolve a Bearer token. All failure modes return the same 401. */
  authenticate(token) {
    const invalid = () => new AppError('UNAUTHENTICATED', 401, '登录状态无效或已过期，请重新登录');
    if (typeof token !== 'string' || token.length < 32 || token.length > 256) throw invalid();
    const hash = sha256Hex(token);
    const session = this.db.prepare('SELECT * FROM sessions WHERE token_hash = ?').get(hash);
    if (!session) {
      constantTimeEqualHex('0'.repeat(64), hash);
      throw invalid();
    }
    if (!constantTimeEqualHex(session.token_hash, hash)) throw invalid();
    const nowMs = Date.now();
    if (session.revoked_at || Date.parse(session.expires_at) <= nowMs) throw invalid();
    const user = this.db.prepare('SELECT * FROM users WHERE id = ?').get(session.user_id);
    if (!user) throw invalid();
    if (user.status !== 'active') throw new AppError('ACCOUNT_DISABLED', 403, '账号已被停用');
    if (nowMs - Date.parse(session.last_seen_at) > 60_000) {
      const seen = new Date(nowMs).toISOString();
      this.db.prepare('UPDATE sessions SET last_seen_at = ? WHERE id = ?').run(seen, session.id);
      session.last_seen_at = seen;
    }
    return { user, session };
  }

  logout(sessionId) {
    this.db
      .prepare('UPDATE sessions SET revoked_at = ? WHERE id = ? AND revoked_at IS NULL')
      .run(this.now(), sessionId);
    return { revoked: true };
  }

  listSessions(userId, currentSessionId) {
    const now = this.now();
    const rows = this.db
      .prepare(
        `SELECT id, device, created_at, last_seen_at, expires_at
         FROM sessions
         WHERE user_id = ? AND revoked_at IS NULL AND expires_at > ?
         ORDER BY last_seen_at DESC, created_at DESC`,
      )
      .all(userId, now);
    return {
      items: rows.map((row) => ({
        id: row.id,
        device: row.device,
        createdAt: row.created_at,
        lastSeenAt: row.last_seen_at,
        expiresAt: row.expires_at,
        current: row.id === currentSessionId,
      })),
    };
  }

  revokeSession(userId, sessionId) {
    const row = this.db
      .prepare('SELECT id FROM sessions WHERE id = ? AND user_id = ?')
      .get(sessionId, userId);
    if (!row) throw notFound('SESSION_NOT_FOUND', '会话不存在');
    this.db
      .prepare('UPDATE sessions SET revoked_at = ? WHERE id = ? AND revoked_at IS NULL')
      .run(this.now(), sessionId);
    return { revoked: true };
  }

  startDouyin() {
    // Build first so an unconfigured provider fails before any state is stored.
    const state = newOpaqueToken(24);
    const authorizeUrl = this.douyin.buildAuthorizeUrl(state);
    const nowMs = Date.now();
    const now = new Date(nowMs).toISOString();
    const expiresAt = isoAfterSeconds(600, nowMs);
    // Expired states can never be accepted again; removing them on each start
    // keeps this unauthenticated write endpoint from accumulating rows forever.
    // Used-but-unexpired rows are retained so a replay still reports the same
    // OAUTH_STATE_INVALID error without revealing whether the state existed.
    this.db.prepare('DELETE FROM oauth_states WHERE expires_at <= ?').run(now);
    this.db
      .prepare(
        `INSERT INTO oauth_states
          (state_hash, provider, redirect_uri, expires_at, used_at, created_at)
         VALUES (?, 'douyin', ?, ?, NULL, ?)`,
      )
      .run(sha256Hex(state), this.config.douyinRedirectUri, expiresAt, now);
    return { authorizeUrl, state, expiresAt };
  }

  async completeDouyin({ code, state, device = '' }) {
    if (!this.douyin.configured) {
      throw providerNotConfigured('douyin', '抖音登录尚未配置');
    }
    if (typeof code !== 'string' || !code.trim() || typeof state !== 'string' || !state.trim()) {
      throw new AppError('VALIDATION_ERROR', 400, '缺少抖音授权 code 或 state', {
        field: !code ? 'code' : 'state',
      });
    }
    code = code.trim();
    state = state.trim();
    const stateHash = sha256Hex(state);
    const stateRow = this.db
      .prepare("SELECT * FROM oauth_states WHERE state_hash = ? AND provider = 'douyin'")
      .get(stateHash);
    const now = this.now();
    if (
      !stateRow ||
      stateRow.used_at ||
      Date.parse(stateRow.expires_at) <= Date.parse(now) ||
      stateRow.redirect_uri !== this.config.douyinRedirectUri
    ) {
      throw new AppError('OAUTH_STATE_INVALID', 400, '抖音登录状态无效或已过期，请重新发起');
    }
    // Consume before the network exchange: an authorization code/state pair
    // cannot be replayed even if the exchange later fails.
    const consumed = this.db
      .prepare(
        `UPDATE oauth_states SET used_at = ?
         WHERE state_hash = ? AND used_at IS NULL AND expires_at > ?`,
      )
      .run(now, stateHash, now);
    if (Number(consumed.changes) !== 1) {
      throw new AppError('OAUTH_STATE_INVALID', 400, '抖音登录状态无效或已过期，请重新发起');
    }

    const tokenSet = await this.douyin.exchangeCode(code);
    const profile = await this.douyin.fetchUser(tokenSet.accessToken, tokenSet.openId);
    const providerUserId = String(profile.openId || tokenSet.openId);
    if (providerUserId !== tokenSet.openId) {
      throw new AppError('OAUTH_PROVIDER_ERROR', 502, '抖音用户标识与授权令牌不一致');
    }
    const nicknameSource = String(profile.nickname || '').trim();
    const fallbackNickname = `抖音幕友${providerUserId.slice(-2)}`;
    const nickname = nicknameSource.length >= 2 && nicknameSource.length <= 16
      ? nicknameSource
      : fallbackNickname.slice(0, 16);
    const createdAt = this.now();

    return withTransaction(this.db, () => {
      let account = this.db
        .prepare(
          "SELECT * FROM oauth_accounts WHERE provider = 'douyin' AND provider_user_id = ?",
        )
        .get(providerUserId);
      let userId;
      if (account) {
        userId = account.user_id;
      } else {
        userId = newId('usr');
        this.db
          .prepare(
            `INSERT INTO users
              (id, phone, nickname, handle, avatar_color, bio, role, status,
               phone_verified_at, profile_completed, created_at, updated_at)
             VALUES (?, NULL, ?, NULL, '#F25A36', '', 'user', 'active', NULL, 0, ?, ?)`,
          )
          .run(userId, nickname, createdAt, createdAt);
        this.db
          .prepare(
            `INSERT INTO oauth_accounts (provider, provider_user_id, user_id, created_at)
             VALUES ('douyin', ?, ?, ?)`,
          )
          .run(providerUserId, userId, createdAt);
      }
      const user = this.db.prepare('SELECT * FROM users WHERE id = ?').get(userId);
      if (!user || user.status !== 'active') {
        throw new AppError('ACCOUNT_DISABLED', 403, '账号已被停用');
      }
      const issued = this.issueSession(user.id, device, createdAt);
      return {
        token: issued.token,
        sessionId: issued.id,
        user: serializeSelfUser(user),
        needsProfile: !Number(user.profile_completed),
        expiresAt: issued.expiresAt,
      };
    });
  }
}
