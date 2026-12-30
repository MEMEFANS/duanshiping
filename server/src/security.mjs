import {
  createHash,
  createHmac,
  randomBytes,
  timingSafeEqual,
} from 'node:crypto';

export function newId(prefix = 'id') {
  return `${prefix}_${randomBytes(10).toString('hex')}`;
}

export function newOpaqueToken(bytes = 32) {
  return randomBytes(bytes).toString('base64url');
}

export function sha256Hex(value) {
  return createHash('sha256').update(value, 'utf8').digest('hex');
}

export function hmacOtp(secret, phone, purpose, code) {
  return createHmac('sha256', secret)
    .update(`${purpose}:${phone}:${code}`, 'utf8')
    .digest('hex');
}

/** Compare two lowercase hex digests without an early-exit character comparison. */
export function constantTimeEqualHex(expectedHex, actualHex) {
  if (typeof expectedHex !== 'string' || typeof actualHex !== 'string') return false;
  const expected = Buffer.from(expectedHex, 'hex');
  const actual = Buffer.from(actualHex, 'hex');
  if (expected.length === 0 || expected.length !== actual.length) return false;
  return timingSafeEqual(expected, actual);
}

export function nowIso() {
  return new Date().toISOString();
}

export function isoAfterSeconds(seconds, fromMs = Date.now()) {
  return new Date(fromMs + seconds * 1000).toISOString();
}

export function isoAfterDays(days, fromMs = Date.now()) {
  return new Date(fromMs + days * 24 * 60 * 60 * 1000).toISOString();
}

export function randomNumericCode(digits = 6) {
  const max = 10 ** digits;
  return String(randomBytes(4).readUInt32BE(0) % max).padStart(digits, '0');
}
