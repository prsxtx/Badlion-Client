import { randomUUID } from 'node:crypto';

export class SprayError extends Error {
  constructor(status, message) { super(message); this.status = status; }
}
const fail = message => { throw new SprayError(422, message); };
const finite = (n, min, max) => typeof n === 'number' && Number.isFinite(n) && n >= min && n <= max;
const isUuid = n => typeof n === 'string' && /^[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}$/.test(n);
export const SPRAY_TTL = 30_000;

/** Ephemeral, bounded decals. Ownership comes exclusively from the authenticated session. */
export function createSprays({ ids, now = Date.now, capacity = 10_000 } = {}) {
  const allowed = new Set(ids), active = new Map(), cooldown = new Map();
  function cleanup() {
    const time = now();
    for (const [id, entry] of active) if (entry.expiresAt <= time) active.delete(id);
    for (const [id, until] of cooldown) if (until <= time) cooldown.delete(id);
  }
  function exchange(owner, body) {
    cleanup();
    if (!body || typeof body !== 'object' || Array.isArray(body)) fail('Invalid request');
    const { scope, dimension, x, y, z, visible, place } = body;
    if (typeof scope !== 'string' || !/^[a-f0-9]{64}$/.test(scope)) fail('Invalid server scope');
    if (typeof dimension !== 'string' || dimension.length > 128 || !/^[a-z0-9_.-]+:[a-z0-9_./-]+$/.test(dimension)) fail('Invalid dimension');
    if (!finite(x,-30_000_000,30_000_000) || !finite(y,-4096,4096) || !finite(z,-30_000_000,30_000_000)) fail('Invalid position');
    if (!Array.isArray(visible) || visible.length > 128 || !visible.every(isUuid)) fail('Invalid visible players');
    const viewers = new Set([owner,...visible]);
    let placed = null;
    if (place !== undefined) {
      if (!place || typeof place !== 'object' || Array.isArray(place)) fail('Invalid spray');
      const { nonce, design, bx, by, bz, face, cx, cy, cz, size, rotation } = place;
      if (!isUuid(nonce) || !allowed.has(design)) fail('Unknown spray');
      if (![bx,by,bz,face,rotation].every(Number.isInteger) || !finite(bx,-30_000_000,30_000_000) || !finite(by,-4096,4096) || !finite(bz,-30_000_000,30_000_000)
          || face < 0 || face > 5 || rotation < 0 || rotation > 3 || !finite(cx,0,1) || !finite(cy,0,1) || !finite(cz,0,1) || !finite(size,.05,.95)) fail('Invalid surface');
      if ((bx+cx-x)**2+(by+cy-y)**2+(bz+cz-z)**2 > 7**2) fail('Surface out of reach');
      const previous = active.get(owner);
      if (previous?.nonce === nonce) {
        if (previous.scope !== scope || previous.dimension !== dimension) fail('Invalid placement replay');
        placed = previous.id; // A network retry never refreshes the lifetime.
      } else {
        if ((cooldown.get(owner) ?? 0) > now()) throw new SprayError(429,'Wait five seconds between sprays');
        if ((!active.has(owner) && active.size >= capacity) || (!cooldown.has(owner) && cooldown.size >= capacity)) throw new SprayError(503,'Spray capacity reached');
        const id = randomUUID(), expiresAt = now()+SPRAY_TTL;
        active.set(owner,{ id, owner, nonce, scope, dimension, design, bx, by, bz, face, cx, cy, cz, size, rotation, expiresAt });
        cooldown.set(owner,now()+5000); placed=id;
      }
    }
    const sprays = [...active.values()].filter(s => s.scope === scope && s.dimension === dimension && viewers.has(s.owner)
      && (s.bx+s.cx-x)**2+(s.by+s.cy-y)**2+(s.bz+s.cz-z)**2 <= 64**2)
      .map(({nonce,scope,dimension,...spray}) => spray);
    return { serverNow: now(), ttlSeconds: 30, placed, sprays };
  }
  return { exchange, cleanup };
}
