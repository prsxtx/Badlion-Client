import { readFile, mkdir, writeFile, rename } from 'node:fs/promises';
import { dirname } from 'node:path';

export class FriendError extends Error {
  constructor(status, message) { super(message); this.status = status; }
}
const validId = value => typeof value === 'string' && /^[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}$/.test(value);
const validName = value => typeof value === 'string' && /^[A-Za-z0-9_]{1,16}$/.test(value);
const pair = (a, b) => [a, b].sort().join('/');

/** Mutually accepted links only. Presence is opt-in, volatile and visible only to friends. */
export async function createFriends({ file = null, now = Date.now } = {}) {
  let data = { format: 1, accounts: {}, links: [], requests: [], blocked: [] };
  if (file) {
    try {
      const raw = await readFile(file, 'utf8');
      if (raw.length > 16_000_000) throw new Error('Friend database too large');
      const loaded = JSON.parse(raw);
      if (loaded.format !== 1 || !loaded.accounts || !Array.isArray(loaded.links) || !Array.isArray(loaded.requests) || !Array.isArray(loaded.blocked)) throw new Error('Invalid friend database');
      for (const [id, value] of Object.entries(loaded.accounts)) if (!validId(id) || !validName(value.name) || typeof value.visible !== 'boolean') throw new Error('Invalid friend account');
      for (const entry of [...loaded.links, ...loaded.blocked]) if (typeof entry !== 'string' || entry.split('/').length !== 2 || !entry.split('/').every(validId)) throw new Error('Invalid friend link');
      for (const request of loaded.requests) if (!validId(request.from) || !validId(request.to) || request.from === request.to || !Number.isSafeInteger(request.createdAt)) throw new Error('Invalid friend request');
      data = loaded;
    } catch (error) { if (error.code !== 'ENOENT') throw error; }
  }
  let queue = Promise.resolve();
  const heartbeats = new Map(), attempts = new Map();
  const mutate = change => {
    const operation = queue.then(async () => {
      const next = structuredClone(data), result = change(next);
      const body = JSON.stringify(next);
      if (Buffer.byteLength(body) > 15_000_000) throw new FriendError(503, 'Friend storage capacity reached');
      if (file) {
        await mkdir(dirname(file), { recursive: true });
        await writeFile(`${file}.tmp`, body, { mode: 0o600 });
        await rename(`${file}.tmp`, file);
      }
      data = next; return result;
    });
    queue = operation.catch(() => {}); return operation;
  };
  const known = (state, id) => { if (!state.accounts[id]) throw new FriendError(409, 'Online Minecraft account required'); };
  const summary = (id, online = false) => ({ uuid: id, name: data.accounts[id]?.name ?? 'Unknown', ...(online ? { online: data.accounts[id]?.visible === true && now() - (heartbeats.get(id) ?? -Infinity) < 75_000 } : {}) });
  return {
    async identify(id, name) {
      if (!validId(id) || !validName(name)) throw new FriendError(400, 'Invalid identity');
      if (data.accounts[id]?.name === name) return;
      await mutate(next => {
        if (!next.accounts[id] && Object.keys(next.accounts).length >= 50_000) throw new FriendError(503, 'Friend capacity reached');
        // An old name is no longer an alias after a verified name change.
        for (const [other, value] of Object.entries(next.accounts)) if (other !== id && value.name.toLowerCase() === name.toLowerCase()) value.lookup = '';
        next.accounts[id] = { name, lookup: name.toLowerCase(), visible: next.accounts[id]?.visible ?? false };
      });
    },
    list(id) {
      known(data, id);
      const friends = data.links.filter(key => key.split('/').includes(id)).map(key => summary(key.split('/').find(other => other !== id), true));
      const requests = data.requests.filter(request => now() - request.createdAt < 30 * 86400_000);
      return { friends, incoming: requests.filter(r => r.to === id).map(r => summary(r.from)),
        outgoing: requests.filter(r => r.from === id).map(r => summary(r.to)), visible: data.accounts[id].visible };
    },
    request(id, name) {
      if (!validName(name)) throw new FriendError(400, 'Invalid Minecraft name');
      const time = now(), rate = attempts.get(id);
      if (rate && time - rate.start < 60_000 && rate.count >= 10) throw new FriendError(429, 'Too many friend requests');
      attempts.set(id, rate && time - rate.start < 60_000 ? { ...rate, count: rate.count + 1 } : { start: time, count: 1 });
      if (attempts.size > 50_000) for (const [key, value] of attempts) if (time - value.start >= 60_000) attempts.delete(key);
      return mutate(next => {
        known(next, id);
        const other = Object.keys(next.accounts).find(key => (next.accounts[key].lookup ?? next.accounts[key].name.toLowerCase()) === name.toLowerCase());
        if (!other || next.blocked.includes(`${other}/${id}`) || next.blocked.includes(`${id}/${other}`)) throw new FriendError(404, 'Player unavailable; they must have used Titans online');
        if (other === id) throw new FriendError(422, 'Cannot add yourself');
        if (next.links.includes(pair(id, other))) throw new FriendError(409, 'Already friends');
        next.requests = next.requests.filter(r => time - r.createdAt < 30 * 86400_000);
        if (next.requests.some(r => r.from === id && r.to === other)) return;
        if (next.requests.filter(r => r.from === id || r.to === id).length >= 100 || next.requests.filter(r => r.to === other).length >= 100) throw new FriendError(409, 'Request limit reached');
        next.requests.push({ from: id, to: other, createdAt: time });
      });
    },
    respond(id, other, accept) {
      if (!validId(other) || typeof accept !== 'boolean') throw new FriendError(400, 'Invalid response');
      return mutate(next => {
        known(next, id);
        if (!next.requests.some(r => r.to === id && r.from === other && now() - r.createdAt < 30 * 86400_000)) throw new FriendError(404, 'Request not found');
        if (accept) {
          for (const player of [id, other]) if (next.links.filter(key => key.split('/').includes(player)).length >= 100) throw new FriendError(409, 'Friend limit reached');
          if (!next.links.includes(pair(id, other))) next.links.push(pair(id, other));
        }
        next.requests = next.requests.filter(r => !((r.from === other && r.to === id) || (r.from === id && r.to === other)));
      });
    },
    remove(id, other, block = false) {
      if (!validId(other) || id === other) throw new FriendError(400, 'Invalid friend');
      return mutate(next => {
        known(next, id);
        next.links = next.links.filter(key => key !== pair(id, other));
        next.requests = next.requests.filter(r => pair(r.from, r.to) !== pair(id, other));
        if (block && !next.blocked.includes(`${id}/${other}`)) {
          if (next.blocked.filter(key => key.startsWith(id + '/')).length >= 200) throw new FriendError(409, 'Block limit reached');
          next.blocked.push(`${id}/${other}`);
        }
      });
    },
    async presence(id, visible) {
      if (typeof visible !== 'boolean') throw new FriendError(400, 'Invalid presence');
      known(data, id);
      if (data.accounts[id].visible !== visible) await mutate(next => { next.accounts[id].visible = visible; });
      if (visible) heartbeats.set(id, now()); else heartbeats.delete(id);
    },
    offline(id) { heartbeats.delete(id); },
    flush: () => queue,
  };
}
