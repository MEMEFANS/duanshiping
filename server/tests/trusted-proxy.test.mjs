import assert from 'node:assert/strict';
import test from 'node:test';
import { normalizeIp, resolveClientIp } from '../src/client-ip.mjs';
import { ConfigError, loadConfig } from '../src/config.mjs';
import { DEFAULT_TEST_ENV, TEST_SECRET, startTestServer } from './helpers.mjs';

test('client IP parser validates literals and right-hops semantics, with safe fallbacks', () => {
  assert.equal(normalizeIp('203.0.113.10'), '203.0.113.10');
  assert.equal(normalizeIp('::ffff:203.0.113.10'), '203.0.113.10');
  assert.equal(normalizeIp('2001:0db8:0000:0000:0000:0000:0000:0001'), '2001:db8::1');
  assert.equal(normalizeIp('[2001:db8::1]:443'), '2001:db8::1');
  assert.equal(normalizeIp('203.0.113.10:443'), '203.0.113.10');
  for (const invalid of ['', 'not-an-ip', '999.1.1.1', '203.0.113.10:abc', '[2001:db8::1', '2001:db8::1%eth0']) {
    assert.equal(normalizeIp(invalid), null, invalid);
  }

  assert.equal(resolveClientIp('::ffff:127.0.0.1', '203.0.113.10', 0), '127.0.0.1');
  assert.equal(resolveClientIp('::ffff:127.0.0.1', '203.0.113.10', 1), '203.0.113.10');
  // Two trusted proxies: the client is the second-from-right XFF entry.
  assert.equal(
    resolveClientIp('127.0.0.1', '198.51.100.1, 203.0.113.7, 192.0.2.10', 2),
    '203.0.113.7',
  );
  assert.equal(resolveClientIp('127.0.0.1', '203.0.113.10, 203.0.113.20', 1), '203.0.113.20');
  // Malformed chains, empty headers and chains shorter than the configured hop
  // count fall back to the socket peer rather than partially trusting a header.
  assert.equal(resolveClientIp('127.0.0.1', 'not-an-ip, 203.0.113.10', 1), '127.0.0.1');
  assert.equal(resolveClientIp('127.0.0.1', '203.0.113.10, nope', 1), '127.0.0.1');
  assert.equal(resolveClientIp('127.0.0.1', '203.0.113.10', 2), '127.0.0.1');
  assert.equal(resolveClientIp('127.0.0.1', '', 1), '127.0.0.1');
  assert.equal(resolveClientIp('127.0.0.1', ['203.0.113.10'], 1), '203.0.113.10');

  assert.equal(loadConfig({ ...DEFAULT_TEST_ENV, TRUSTED_PROXY_HOPS: '2' }, { loadDotEnv: false }).trustedProxyHops, 2);
  for (const bad of ['-1', '11', '1.5', 'abc']) {
    assert.throws(
      () => loadConfig({ ...DEFAULT_TEST_ENV, TRUSTED_PROXY_HOPS: bad }, { loadDotEnv: false }),
      ConfigError,
    );
  }
  assert.equal(loadConfig({ ...DEFAULT_TEST_ENV, APP_SECRET: TEST_SECRET }, { loadDotEnv: false }).trustedProxyHops, 0);
});

test('trusted proxy is disabled by default: spoofed X-Forwarded-For is ignored for OTP IP limits', async (t) => {
  const app = await startTestServer({
    OTP_IP_DAILY_LIMIT: '1',
    OTP_PHONE_DAILY_LIMIT: '100',
    OTP_RESEND_SECONDS: '0',
    TRUSTED_PROXY_HOPS: '0',
  });
  t.after(() => app.close());

  const first = await app.request('POST', '/api/v1/auth/otp/request', {
    body: { phone: '13900000401' },
    headers: { 'x-forwarded-for': '203.0.113.10' },
  });
  assert.equal(first.status, 200, first.text);

  // A different spoofed address must not buy another allowance: by default the
  // socket peer (127.0.0.1) is the rate-limit key for both requests.
  const second = await app.request('POST', '/api/v1/auth/otp/request', {
    body: { phone: '13900000402' },
    headers: { 'x-forwarded-for': '203.0.113.11' },
  });
  assert.equal(second.status, 429);
  assert.equal(second.json.error.code, 'OTP_RATE_LIMITED');
  assert.equal(second.json.error.details.scope, 'ip');
  const events = app.db.prepare('SELECT ip FROM otp_rate_events ORDER BY id').all();
  assert.deepEqual(events.map((row) => row.ip), ['127.0.0.1']);
});

test('trusted proxy hops select the rightmost trusted XFF entry and fallback safely to socket IP', async (t) => {
  const app = await startTestServer({
    OTP_IP_DAILY_LIMIT: '1',
    OTP_PHONE_DAILY_LIMIT: '100',
    OTP_RESEND_SECONDS: '0',
    TRUSTED_PROXY_HOPS: '1',
  });
  t.after(() => app.close());
  assert.equal(app.config.trustedProxyHops, 1);
  const send = (phone, forwardedFor) =>
    app.request('POST', '/api/v1/auth/otp/request', {
      body: { phone },
      headers: forwardedFor === undefined ? {} : { 'x-forwarded-for': forwardedFor },
    });

  assert.equal((await send('13900000411', '203.0.113.10')).status, 200);
  assert.equal((await send('13900000412', '203.0.113.11')).status, 200);
  const sameClient = await send('13900000413', '203.0.113.10');
  assert.equal(sameClient.status, 429);
  assert.equal(sameClient.json.error.details.scope, 'ip');

  // Malformed header -> socket fallback (127.0.0.1), which has no events yet.
  assert.equal((await send('13900000414', 'not-an-ip')).status, 200);
  const socketFallbackAgain = await send('13900000415', 'another-bad-value');
  assert.equal(socketFallbackAgain.status, 429);

  // With one proxy hop, a multi-entry XFF string uses its right-most validated
  // entry. An earlier attacker-supplied entry is not selected.
  assert.equal((await send('13900000416', '198.51.100.9, 203.0.113.12')).status, 200);
  const sameRightmost = await send('13900000417', '192.0.2.99, 203.0.113.12');
  assert.equal(sameRightmost.status, 429);
  assert.equal(sameRightmost.json.error.details.scope, 'ip');

  const addresses = app.db.prepare('SELECT DISTINCT ip FROM otp_rate_events ORDER BY ip').all().map((row) => row.ip);
  assert.ok(addresses.includes('203.0.113.10'));
  assert.ok(addresses.includes('203.0.113.11'));
  assert.ok(addresses.includes('203.0.113.12'));
  assert.ok(addresses.includes('127.0.0.1'));
  assert.equal(addresses.includes('198.51.100.9'), false);
  assert.equal(addresses.includes('192.0.2.99'), false);
});
