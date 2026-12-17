import { createHash, randomBytes } from 'node:crypto';
import { BacError } from './bac.mjs';

const CODE_TTL = 2 * 60_000;
const SESSION_TTL = 15 * 60_000;
const COOKIE = '__Secure-bac_staff';
const hash = secret => createHash('sha256').update(secret).digest('hex');
const token = bytes => randomBytes(bytes).toString('base64url');

export function createBacStaffSessions({ now, rank }) {
  const codes = new Map();
  const sessions = new Map();

  function staff(account) {
    if (!['admin', 'owner'].includes(rank(account).rank)) throw new BacError(403, 'Launcher Admin or Owner required');
    return account;
  }

  function prune(map, at) {
    for (const [digest, entry] of map) {
      if (entry.expiresAt <= at) map.delete(digest);
    }
  }

  function issue(account) {
    staff(account);
    const time = now();
    prune(codes, time);
    for (const [digest, entry] of codes) if (entry.account === account) codes.delete(digest);
    if (codes.size >= 256) throw new BacError(503, 'BAC pairing is busy');
    const code = token(16);
    codes.set(hash(code), { account, expiresAt: time + CODE_TTL });
    return { code, expiresAt: time + CODE_TTL };
  }

  function consume(code) {
    if (typeof code !== 'string' || !/^[A-Za-z0-9_-]{22}$/.test(code)) throw new BacError(401, 'Invalid BAC pairing code');
    const digest = hash(code);
    const entry = codes.get(digest);
    codes.delete(digest);
    const time = now();
    if (!entry || entry.expiresAt <= time) throw new BacError(401, 'Invalid BAC pairing code');
    return staff(entry.account);
  }

  function exchange(code) {
    const account = consume(code);
    const time = now();
    prune(sessions, time);
    if (sessions.size >= 512) throw new BacError(503, 'BAC dashboard is busy');
    const session = token(32);
    sessions.set(hash(session), { account, expiresAt: time + SESSION_TTL });
    return session;
  }

  function cookie(session, maxAge = SESSION_TTL / 1_000) {
    return `${COOKIE}=${session}; Path=/v1/bac/staff/; Max-Age=${maxAge}; HttpOnly; Secure; SameSite=Strict`;
  }

  function cookieValue(header = '') {
    return header.split(';').map(part => part.trim()).find(part => part.startsWith(COOKIE + '='))?.slice(COOKIE.length + 1);
  }

  function authenticate(header) {
    const secret = cookieValue(header);
    if (!secret || !/^[A-Za-z0-9_-]{43}$/.test(secret)) throw new BacError(401, 'BAC dashboard sign-in required');
    const digest = hash(secret);
    const entry = sessions.get(digest);
    if (!entry || entry.expiresAt <= now()) {
      sessions.delete(digest);
      throw new BacError(401, 'BAC dashboard sign-in expired');
    }
    return staff(entry.account);
  }

  function end(header) {
    const secret = cookieValue(header);
    if (secret) sessions.delete(hash(secret));
    return cookie('', 0);
  }

  return { issue, consume, exchange, cookie, authenticate, end, staff };
}
