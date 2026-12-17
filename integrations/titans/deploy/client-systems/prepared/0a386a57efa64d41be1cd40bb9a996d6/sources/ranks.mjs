import { readFile, mkdir, writeFile, rename } from 'node:fs/promises';
import { dirname } from 'node:path';

export const RANKS = Object.freeze(['user', 'insider', 'mod', 'srmod', 'admin', 'twitch', 'youtube', 'beta', 'vip', 'insiderplus', 'owner']);
export const canAccessBeta = rank => ['beta', 'admin', 'owner'].includes(rank);
export const canUseStaffCosmetics = rank => ['srmod', 'admin', 'owner', 'vip'].includes(rank);
export const hasInsiderAccess = rank => ['insider', 'insiderplus', 'mod', 'srmod', 'admin', 'owner', 'vip'].includes(rank);
export const MAX_DURATION = 10 * 366 * 24 * 60 * 60;
export class RankError extends Error {
  constructor(status, message) { super(message); this.status = status; }
}
const validUuid = value => typeof value === 'string' && /^[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}$/.test(value);
const validName = value => typeof value === 'string' && /^[A-Za-z0-9_]{1,16}$/.test(value);
const validActor = value => typeof value === 'string' && /^[0-9]{17,22}$/.test(value);

/** Rank grants are independent of client-owned cosmetic selections and never accepted from them. */
export async function createRanks({ file = null, now = Date.now } = {}) {
  const grants = new Map();
  let audit = [];
  let queue = Promise.resolve();
  if (file) {
    try {
      const raw = await readFile(file, 'utf8');
      if (raw.length > 16_000_000) throw new Error('Rank database too large');
      const stored = JSON.parse(raw);
      if (stored.format !== 1 || !Array.isArray(stored.grants) || stored.grants.length > 50_000) throw new Error('Invalid rank database');
      if (stored.audit !== undefined) {
        if (!Array.isArray(stored.audit) || stored.audit.length > 2000 || stored.audit.some(event => !validUuid(event.uuid) || !validActor(event.actor) || !Number.isSafeInteger(event.at) || !RANKS.includes(event.rank))) throw new Error('Invalid rank audit history');
        audit = stored.audit;
      }
      for (const grant of stored.grants) {
        if (!validUuid(grant.uuid) || !validName(grant.name) || !validActor(grant.actor) || !RANKS.includes(grant.rank) || grant.rank === 'user'
            || !Number.isSafeInteger(grant.updatedAt) || !(grant.expiresAt === null || Number.isSafeInteger(grant.expiresAt) && grant.expiresAt > grant.updatedAt)) throw new Error('Invalid rank grant');
        if (grant.expiresAt === null || grant.expiresAt > now()) grants.set(grant.uuid, grant);
      }
    } catch (error) { if (error.code !== 'ENOENT') throw error; }
  }
  function get(id) {
    const grant = grants.get(id);
    return grant && (grant.expiresAt === null || grant.expiresAt > now())
      ? { rank: grant.rank, rankExpiresAt: grant.expiresAt }
      : { rank: 'user', rankExpiresAt: null };
  }
  function assign({ uuid, name, rank, durationSeconds = null, actor }) {
    if (!validUuid(uuid) || !validName(name) || !validActor(actor)) throw new RankError(400, 'Invalid rank identity');
    if (!RANKS.includes(rank)) throw new RankError(422, 'Unknown rank');
    if (durationSeconds !== null && (!Number.isSafeInteger(durationSeconds) || durationSeconds < 60 || durationSeconds > MAX_DURATION)) throw new RankError(422, 'Duration must be 60 seconds to 10 years');
    if (rank === 'user' && durationSeconds !== null) throw new RankError(422, 'User is the permanent default rank');
    const operation = queue.then(async () => {
      const next = new Map(grants);
      const previous = get(uuid);
      for (const [id, grant] of next) if (grant.expiresAt !== null && grant.expiresAt <= now()) next.delete(id);
      if (rank === 'user') next.delete(uuid);
      else {
        if (!next.has(uuid) && next.size >= 50_000) throw new RankError(503, 'Rank capacity reached');
        next.set(uuid, { uuid, name, rank, expiresAt: durationSeconds === null ? null : now() + durationSeconds * 1000, updatedAt: now(), actor });
      }
      const history = [...audit, { uuid, name, actor, at: now(), previous, rank, expiresAt: next.get(uuid)?.expiresAt ?? null }].slice(-2000);
      if (file) {
        await mkdir(dirname(file), { recursive: true });
        await writeFile(`${file}.tmp`, JSON.stringify({ format: 1, grants: [...next.values()], audit: history }), { mode: 0o600 });
        await rename(`${file}.tmp`, file);
      }
      grants.clear(); for (const [id, grant] of next) grants.set(id, grant);
      audit = history;
      return { uuid, name, ...get(uuid) };
    });
    queue = operation.catch(() => {}); return operation;
  }
  return { get, assign, history: () => structuredClone(audit), expiring:()=>[...grants.values()].filter(g=>g.expiresAt!==null&&g.expiresAt>now()).sort((a,b)=>a.expiresAt-b.expiresAt).slice(0,50).map(({uuid,name,rank,expiresAt})=>({uuid,name,rank,expiresAt})), flush: () => queue };
}
