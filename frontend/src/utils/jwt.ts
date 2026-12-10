/**
 * Minimal client-side JWT payload decoding (no signature verification — that is
 * the backend's job; here we only read the `exp` claim to drop stale tokens).
 */

export interface JwtPayload {
  sub?: string;
  email?: string;
  phone?: string;
  exp?: number;
  [key: string]: unknown;
}

/** Decode the payload section of a JWT. Returns null for malformed tokens. */
export function decodeJwt(token: string): JwtPayload | null {
  try {
    const part = token.split('.')[1];
    if (!part) return null;
    const base64 = part.replace(/-/g, '+').replace(/_/g, '/');
    const padded = base64 + '='.repeat((4 - (base64.length % 4)) % 4);
    const binary = atob(padded);
    // Handle multi-byte UTF-8 characters in the payload (email, name, ...)
    const json = decodeURIComponent(
      binary
        .split('')
        .map((c) => `%${`00${c.charCodeAt(0).toString(16)}`.slice(-2)}`)
        .join(''),
    );
    return JSON.parse(json) as JwtPayload;
  } catch {
    return null;
  }
}

/** True if the token is missing, malformed or past its `exp` (with a small clock skew). */
export function isTokenExpired(token: string | null | undefined): boolean {
  if (!token) return true;
  const payload = decodeJwt(token);
  if (!payload || typeof payload.exp !== 'number') return true;
  const skewMs = 5_000;
  return payload.exp * 1000 <= Date.now() + skewMs;
}
