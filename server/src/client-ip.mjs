import net from 'node:net';

/**
 * Validate and canonicalize a single client address. Returns null for anything
 * that is not an IP literal. A single optional :port (or [IPv6]:port) is
 * tolerated because some reverse proxies emit it in X-Forwarded-For.
 */
export function normalizeIp(raw) {
  let value = String(raw ?? '').trim();
  if (!value) return null;

  if (value.startsWith('[')) {
    const end = value.indexOf(']');
    if (end <= 1) return null;
    const inside = value.slice(1, end);
    const rest = value.slice(end + 1);
    if (rest) {
      if (!/^:\d{1,5}$/.test(rest)) return null;
      const port = Number(rest.slice(1));
      if (!Number.isInteger(port) || port < 1 || port > 65535) return null;
    }
    value = inside;
  } else if (/^\d{1,3}(?:\.\d{1,3}){3}:\d{1,5}$/.test(value)) {
    const colon = value.lastIndexOf(':');
    const port = Number(value.slice(colon + 1));
    if (!Number.isInteger(port) || port < 1 || port > 65535) return null;
    value = value.slice(0, colon);
  }

  if (value.toLowerCase().startsWith('::ffff:') && net.isIP(value.slice(7)) === 4) {
    value = value.slice(7);
  }
  const version = net.isIP(value);
  if (version === 0) return null;
  if (version === 6) {
    if (value.includes('%')) return null;
    try {
      // URL parsing gives a canonical compressed IPv6 spelling.
      return new URL(`http://[${value}]/`).hostname.slice(1, -1).toLowerCase();
    } catch {
      return null;
    }
  }
  return value;
}

/**
 * Resolve the client IP for rate-limiting and logs.
 *
 * TRUSTED_PROXY_HOPS is the number of reverse proxies in front of this server
 * (0 disables header trust). With one proxy, the right-most XFF entry is the
 * address that proxy observed; with two trusted proxies, the second-from-right
 * entry is used. The socket peer is not in XFF, so the index is
 * xff.length - hops. Any malformed entry or an insufficient chain falls back to
 * the socket peer instead of partially trusting attacker input.
 */
export function resolveClientIp(remoteAddress, forwardedFor, trustedProxyHops = 0) {
  const socketIp = normalizeIp(remoteAddress) || String(remoteAddress || '').slice(0, 100);
  const hops = Number.isSafeInteger(trustedProxyHops) && trustedProxyHops > 0 ? trustedProxyHops : 0;
  if (hops === 0) return socketIp;

  const header = Array.isArray(forwardedFor) ? forwardedFor.join(',') : String(forwardedFor || '');
  if (!header.trim()) return socketIp;
  const tokens = header.split(',').map((token) => token.trim());
  if (tokens.length < hops || tokens.some((token) => !token)) return socketIp;
  const normalized = [];
  for (const token of tokens) {
    const ip = normalizeIp(token);
    if (!ip) return socketIp;
    normalized.push(ip);
  }
  return normalized[normalized.length - hops] || socketIp;
}
