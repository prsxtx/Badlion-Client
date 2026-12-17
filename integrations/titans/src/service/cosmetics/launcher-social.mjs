import { createHash, randomBytes, randomUUID } from 'node:crypto';
import { readFile, writeFile, mkdir, rename } from 'node:fs/promises';
import { dirname } from 'node:path';
import { WebSocketServer } from 'ws';

export class ChatError extends Error {
  constructor(status, message) { super(message); this.status = status; }
}
const fail = (status, message) => { throw new ChatError(status, message); };
const id = value => {
  if (typeof value !== 'string' || !/^[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(value)) fail(400, 'Invalid player');
  return value.toLowerCase();
};
const pair = (a, b) => [a, b].sort().join('/');
const hash = value => createHash('sha256').update(value).digest('hex');
const text = (value, length) => {
  if (typeof value !== 'string' || !value.trim() || [...value].length > length || /[\x00-\x08\x0b-\x1f\x7f]/.test(value)) fail(422, 'Invalid text');
  return value.trim();
};
const paths = /^\/(groups(?:\/|$)|social\/|players\/|account\/(?:login|status)|v1\/(?:party|sessions\/invites))/;

/** Authenticated launcher chat. No access tokens or session keys are written to disk. */
export async function createLauncherSocial({ file = null, now = Date.now, verifySession, readJson, send }) {
  let state = { format: 1, nextGroup: 1, nextMessage: 1, nextRequest: 1, accounts: {}, friends: {}, requests: [], blocked: [], groups: {}, parties: {}, invites: [] };
  if (file) {
    try {
      const bytes = await readFile(file, 'utf8');
      if (Buffer.byteLength(bytes) > 64_000_000) throw new Error('Chat storage is too large');
      const stored = JSON.parse(bytes);
      if (stored.format !== 1 || !stored.accounts || !stored.groups || !Array.isArray(stored.requests) || !Array.isArray(stored.blocked)
          || !Number.isSafeInteger(stored.nextGroup) || !Number.isSafeInteger(stored.nextMessage)) throw new Error('Invalid chat storage');
      for (const [uuid, account] of Object.entries(stored.accounts)) {
        id(uuid); if (!/^[A-Za-z0-9_]{1,16}$/.test(account.name)) throw new Error('Invalid stored identity');
      }
      for (const group of Object.values(stored.groups)) {
        if (!Array.isArray(group.members) || group.members.length > 16 || !Array.isArray(group.messages) || group.messages.length > 2000) throw new Error('Invalid stored group');
        group.members.forEach(id);
      }
      state = stored;
    } catch (error) { if (error.code !== 'ENOENT') throw error; }
  }
  let queue = Promise.resolve();
  const sessions = new Map(), proofs = new Map(), sockets = new Map(), rates = new Map();
  const stamp = () => new Date(now()).toISOString();
  const mutate = change => {
    const operation = queue.then(async () => {
      const next = structuredClone(state), result = change(next);
      const body = JSON.stringify(next);
      if (Buffer.byteLength(body) > 60_000_000) fail(503, 'Chat storage capacity reached');
      if (file) {
        await mkdir(dirname(file), { recursive: true });
        await writeFile(file + '.tmp', body, { mode: 0o600 });
        await rename(file + '.tmp', file);
      }
      state = next; return result;
    });
    queue = operation.catch(() => {}); return operation;
  };
  const blocked = (a, b, data = state) => data.blocked.some(entry => entry.owner === a && entry.player === b || entry.owner === b && entry.player === a);
  const friends = (a, b, data = state) => Boolean(data.friends[pair(a, b)]) && !blocked(a, b, data);
  const online = uuid => state.accounts[uuid]?.status !== 'offline' && [...(sockets.get(uuid) ?? [])].some(socket => socket.readyState === 1);
  const notify = (players, value) => {
    const packet = JSON.stringify(value);
    for (const uuid of new Set(players)) for (const socket of sockets.get(uuid) ?? []) {
      if (socket.readyState === 1 && socket.bufferedAmount < 128_000) socket.send(packet);
      else socket.terminate();
    }
  };
  const roster = players => notify(players, { type: 'GroupsChanged' });
  const groupFor = (uuid, groupId, data = state) => {
    const group = data.groups[groupId];
    if (!group || !group.members.includes(uuid)) fail(403, 'Not a member of this conversation');
    return group;
  };
  const summary = (group, actor) => {
    const last = group.messages.at(-1);
    return { id: group.id, kind: group.kind, name: group.name, members: group.members,
      last_message: last ? { content: last.content, sender: last.sender, sent_at: last.sent_at } : null,
      unread: Boolean(last && last.sender !== actor && last.id > (group.read[actor] ?? 0)), special: group.kind === 'party' };
  };
  const rate = (actor, limit = 60) => {
    const previous = rates.get(actor), value = previous && now() - previous.start < 60_000 ? previous : { start: now(), count: 0 };
    rates.set(actor, value); if (++value.count > limit) fail(429, 'Too many chat changes; try again in a minute');
  };
  function authorize(request) {
    const raw = request.headers.authorization ?? '';
    if (!/^Bearer [A-Za-z0-9_-]{43}$/.test(raw)) fail(401, 'Sign in to Badlion Launcher');
    const session = sessions.get(hash(raw.slice(7)));
    if (!session || session.expiresAt <= now()) fail(401, 'Chat session expired');
    return session;
  }
  async function login(url, response) {
    const name = url.searchParams.get('username'), proof = url.searchParams.get('server_id');
    if (!/^[A-Za-z0-9_]{1,16}$/.test(name ?? '') || !/^[a-f0-9]{40}$/.test(proof ?? '')) fail(400, 'Invalid Minecraft proof');
    for (const [key, expires] of proofs) if (expires <= now()) proofs.delete(key);
    for (const [key, value] of sessions) if (value.expiresAt <= now()) sessions.delete(key);
    if (proofs.has(proof)) fail(401, 'Minecraft proof was already used');
    if (proofs.size >= 10_000 || sessions.size >= 10_000) fail(503, 'Chat authentication capacity reached');
    proofs.set(proof, now() + 180_000);
    const verified = await verifySession(name, proof);
    if (!verified || verified.name?.toLowerCase() !== name.toLowerCase() || !/^[a-f0-9]{32}$/i.test(verified.id ?? '')) fail(401, 'Minecraft identity could not be verified');
    const uuid = verified.id.toLowerCase().replace(/^(.{8})(.{4})(.{4})(.{4})(.{12})$/, '$1-$2-$3-$4-$5');
    await mutate(next => {
      if (!next.accounts[uuid] && Object.keys(next.accounts).length >= 50_000) fail(503, 'Chat account capacity reached');
      for (const [other, account] of Object.entries(next.accounts)) if (other !== uuid && account.name.toLowerCase() === verified.name.toLowerCase()) account.lookup = false;
      next.accounts[uuid] = { name: verified.name, lookup: true, status: next.accounts[uuid]?.status ?? 'online' };
    });
    const token = randomBytes(32).toString('base64url');
    sessions.set(hash(token), { uuid, expiresAt: now() + 6 * 60 * 60_000 });
    send(response, 200, { token });
  }
  async function route(request, response) {
    const url = new URL(request.url, 'http://localhost'), path = url.pathname, method = request.method;
    if (!paths.test(path)) return false;
    if (path === '/account/login' && method === 'POST') { await login(url, response); return true; }
    const actor = authorize(request).uuid;
    if (path === '/v1/party' && method === 'GET' && !partyFor(actor)) {
      response.writeHead(204, { 'Cache-Control': 'no-store' }); response.end(); return true;
    }
    if (method !== 'GET') rate(actor);
    const hasBody = Number(request.headers['content-length'] ?? 0) > 0 || Boolean(request.headers['transfer-encoding']);
    const body = ['POST', 'PUT', 'PATCH'].includes(method) && hasBody ? await readJson(request) : {};
    let result = { ok: true };
    if (path === '/groups' && method === 'GET') result = Object.values(state.groups).filter(group => group.members.includes(actor)).map(group => summary(group, actor));
    else if (path === '/groups' && method === 'POST') {
      const name = text(body.name, 48);
      if (!Array.isArray(body.members) || body.members.length > 15) fail(422, 'Choose up to 15 friends');
      const members = [...new Set([actor, ...body.members.map(id)])];
      result = await mutate(next => {
        if (members.some(player => player !== actor && !friends(actor, player, next))) fail(403, 'Only mutual friends may be added');
        if (Object.keys(next.groups).length >= 10_000 || members.some(player => Object.values(next.groups).filter(group => group.members.includes(player)).length >= 100)) fail(409, 'Conversation limit reached');
        const group = { id: next.nextGroup++, kind: 'group', name, owner: actor, members, messages: [], read: {} };
        next.groups[group.id] = group; return summary(group, actor);
      }); roster(members);
    } else if (/^\/groups\/dm\/[^/]+$/.test(path) && method === 'POST') {
      const other = id(path.split('/').at(-1));
      result = await mutate(next => {
        if (other === actor || !friends(actor, other, next)) fail(403, 'Add and accept this friend first');
        let group = Object.values(next.groups).find(group => group.kind === 'dm' && group.members.includes(actor) && group.members.includes(other));
        if (!group) {
          if (Object.keys(next.groups).length >= 10_000 || [actor, other].some(player => Object.values(next.groups).filter(value => value.members.includes(player)).length >= 100)) fail(409, 'Conversation limit reached');
          group = { id: next.nextGroup++, kind: 'dm', name: null, owner: actor, members: [actor, other], messages: [], read: {} };
          next.groups[group.id] = group;
        } return summary(group, actor);
      }); roster([actor, other]);
    } else if (/^\/groups\/\d+\//.test(path)) {
      const parts = path.split('/'), groupId = Number(parts[2]);
      if (parts[3] === 'members' && parts.length === 5 && method === 'DELETE' && id(parts[4]) === actor && !state.groups[groupId]?.members.includes(actor)) {
        send(response, 200, { ok: true }); return true;
      }
      const group = groupFor(actor, groupId);
      if (parts[3] === 'members' && parts.length === 5) {
        const player = id(parts[4]);
        await mutate(next => {
          const current = groupFor(actor, groupId, next);
          if (current.kind !== 'group') fail(403, 'Use party controls for this conversation');
          if (method === 'POST') {
            if (!friends(actor, player, next) || current.members.some(member => blocked(member, player, next))) fail(403, 'Choose a mutual friend');
            if (current.members.length >= 16) fail(409, 'Group is full');
            if (!current.members.includes(player)) current.members.push(player);
          } else if (method === 'DELETE') {
            if (player !== actor && current.owner !== actor) fail(403, 'Only the group owner can remove another member');
            current.members = current.members.filter(member => member !== player);
            delete current.read[player];
            if (current.owner === player) current.owner = current.members[0];
            if (!current.members.length) delete next.groups[groupId];
          } else fail(405, 'Unsupported member operation');
        }); roster([...group.members, player]);
      } else if (parts[3] === 'messages' && parts.length === 4 && method === 'GET') {
        const before = url.searchParams.has('before') ? Number(url.searchParams.get('before')) : Infinity;
        const limit = url.searchParams.has('limit') ? Number(url.searchParams.get('limit')) : 50;
        if (!(before === Infinity || Number.isSafeInteger(before) && before > 0) || !Number.isInteger(limit) || limit < 1 || limit > 200) fail(400, 'Invalid history page');
        result = group.messages.filter(message => message.id < before).slice(-limit).map(({ id, sender, content, sent_at, edited_at }) => ({ id, sender, content, sent_at, edited_at }));
      } else if (parts[3] === 'messages' && parts.length === 4 && method === 'POST') {
        const content = text(body.content, 512), key = id(body.idempotency_key);
        let created = false;
        result = await mutate(next => {
          const current = groupFor(actor, groupId, next);
          if (current.members.some(member => member !== actor && blocked(actor, member, next))) fail(403, 'Messaging is blocked');
          const duplicate = current.messages.find(message => message.sender === actor && message.key === key);
          if (duplicate) {
            if (duplicate.content !== content) fail(409, 'The message key was already used');
            return duplicate;
          }
          created = true;
          const message = { id: next.nextMessage++, sender: actor, content, sent_at: stamp(), edited_at: null, key };
          current.messages.push(message); current.messages = current.messages.slice(-2000); current.read[actor] = message.id;
          return message;
        });
        if (created) notify(group.members, { type: 'GroupMessageReceived', group_id: groupId, message_id: result.id, sender: actor, content, session_invite_id: null, session_invite_status: null });
        const { key: ignored, ...publicMessage } = result; result = publicMessage;
      } else if (parts[3] === 'messages' && parts.length === 5 && ['PATCH', 'DELETE'].includes(method)) {
        const messageId = Number(parts[4]);
        const content = method === 'PATCH' ? text(body.content, 512) : null;
        result = await mutate(next => {
          const current = groupFor(actor, groupId, next), message = current.messages.find(message => message.id === messageId);
          if (!message || message.sender !== actor) fail(403, 'Only your own messages can be changed');
          if (method === 'DELETE') { current.messages = current.messages.filter(message => message.id !== messageId); return { ok: true }; }
          message.content = content; message.edited_at = stamp(); const { key, ...publicMessage } = message; return publicMessage;
        });
        notify(group.members, { type: method === 'PATCH' ? 'GroupMessageEdited' : 'GroupMessageDeleted', group_id: groupId, message_id: messageId, ...(content ? { content } : {}) });
      } else if (parts[3] === 'read' && parts.length === 5 && method === 'POST') {
        const messageId = Number(parts[4]);
        if (!Number.isSafeInteger(messageId) || !group.messages.some(message => message.id === messageId)) fail(400, 'Unknown message');
        await mutate(next => { const current = groupFor(actor, groupId, next); current.read[actor] = Math.max(current.read[actor] ?? 0, messageId); });
      } else fail(404, 'Chat route not found');
    } else if (path === '/account/status') {
      if (method === 'PUT') {
        if (!['online', 'offline'].includes(body.status)) fail(400, 'Invalid online status');
        await mutate(next => { next.accounts[actor].status = body.status; }); publishPresence(actor);
      } else if (method !== 'GET') fail(405, 'Unsupported status operation');
      result = { status: state.accounts[actor].status };
    } else if (path.startsWith('/social/')) result = await socialRoute(actor, path, method);
    else if (path === '/players/resolve' && method === 'POST') {
      if (!Array.isArray(body.ids) || body.ids.length > 100) fail(400, 'Resolve up to 100 players');
      result = { players: body.ids.map(id).filter(uuid => state.accounts[uuid]).map(uuid => ({ id: uuid, username: state.accounts[uuid].name })) };
    } else if (path.startsWith('/players/by-username/') && method === 'GET') {
      const name = decodeURIComponent(path.split('/').at(-1));
      if (!/^[A-Za-z0-9_]{1,16}$/.test(name)) fail(400, 'Invalid Minecraft name');
      const found = Object.entries(state.accounts).find(([, account]) => account.lookup !== false && account.name.toLowerCase() === name.toLowerCase());
      if (!found) fail(404, 'This player has not signed into Badlion Launcher yet');
      result = { id: found[0], username: found[1].name };
    } else if (path === '/v1/sessions/invites/incoming' && method === 'GET') result = [];
    else if (path.startsWith('/v1/party')) result = await partyRoute(actor, path, method, body);
    else fail(404, 'Chat route not found');
    send(response, 200, result); return true;
  }

  async function socialRoute(actor, path, method) {
    const parts = path.split('/');
    if (path === '/social/friends' && method === 'GET') return Object.entries(state.friends).filter(([key]) => key.split('/').includes(actor)).map(([key, since]) => {
      const player = key.split('/').find(player => player !== actor); return { player, since, kind: 'friend', online: online(player) };
    });
    if (path === '/social/blocked' && method === 'GET') return state.blocked.filter(entry => entry.owner === actor).map(({ player, since }) => ({ player, since }));
    if (['/social/requests/incoming', '/social/requests/outgoing'].includes(path) && method === 'GET') {
      const incoming = path.endsWith('/incoming');
      return state.requests.filter(request => (incoming ? request.to : request.from) === actor).map(request => ({ id: request.id, player: incoming ? request.from : request.to, created_at: request.created_at }));
    }
    let changed = [actor], result = { ok: true };
    if (parts[2] === 'requests' && parts.length === 4 && method === 'POST') {
      const other = id(parts[3]); changed.push(other);
      result = await mutate(next => {
        if (!next.accounts[other] || actor === other || blocked(actor, other, next)) fail(404, 'Player unavailable');
        if (friends(actor, other, next)) return null;
        let request = next.requests.find(request => request.from === actor && request.to === other);
        if (!request) {
          if (next.requests.filter(request => request.from === actor || request.to === other).length >= 100) fail(409, 'Friend request limit reached');
          request = { id: next.nextRequest++, from: actor, to: other, created_at: stamp() }; next.requests.push(request);
        }
        return { id: request.id, player: other, created_at: request.created_at };
      });
      if (result) notify([other], { type: 'FriendRequestReceived', request_id: result.id, sender: actor });
    } else if (parts[2] === 'requests' && ['POST', 'DELETE'].includes(method)) {
      const requestId = Number(parts[3]), request = state.requests.find(request => request.id === requestId);
      if (!request || ![request.from, request.to].includes(actor)) fail(404, 'Friend request not found');
      changed.push(request.from, request.to);
      await mutate(next => {
        const current = next.requests.find(request => request.id === requestId);
        if (!current) fail(404, 'Friend request not found');
        if (method === 'POST') {
          if (parts.length !== 5 || current.to !== actor || !['accept', 'decline'].includes(parts[4])) fail(403, 'Only the recipient may respond');
          if (parts[4] === 'accept') {
            if (blocked(current.from, current.to, next)) fail(403, 'Player is blocked');
            if ([current.from, current.to].some(player => Object.keys(next.friends).filter(key => key.split('/').includes(player)).length >= 100)) fail(409, 'Friend limit reached');
            next.friends[pair(current.from, current.to)] = stamp();
          }
        } else if (current.from !== actor || parts.length !== 4) fail(403, 'Only the sender may cancel');
        next.requests = next.requests.filter(value => parts[4] === 'accept' ? pair(value.from, value.to) !== pair(current.from, current.to) : value.id !== requestId);
      });
      notify(changed, { type: 'FriendRequestUpdated', request_id: requestId, status: parts[4] ?? 'cancelled' });
    } else if (['friends', 'blocked'].includes(parts[2]) && parts.length === 4) {
      const other = id(parts[3]); if (actor === other) fail(400, 'Choose another player'); changed.push(other);
      await mutate(next => {
        if (parts[2] === 'friends' && method === 'DELETE' || parts[2] === 'blocked' && method === 'POST') {
          delete next.friends[pair(actor, other)];
          next.requests = next.requests.filter(request => pair(request.from, request.to) !== pair(actor, other));
          if (parts[2] === 'blocked' && !next.blocked.some(entry => entry.owner === actor && entry.player === other)) {
            if (next.blocked.filter(entry => entry.owner === actor).length >= 200) fail(409, 'Block limit reached');
            next.blocked.push({ owner: actor, player: other, since: stamp() });
          }
        } else if (parts[2] === 'blocked' && method === 'DELETE') next.blocked = next.blocked.filter(entry => entry.owner !== actor || entry.player !== other);
        else fail(405, 'Unsupported friendship operation');
      }); notify([actor], { type: 'FriendRemoved', player: other }); notify([other], { type: 'FriendRemoved', player: actor }); publishPresence(actor); publishPresence(other);
    } else fail(404, 'Social route not found');
    roster(changed); return result;
  }

  const partyFor = actor => Object.values(state.parties).find(party => party.members.some(member => member.player === actor));
  const partyView = party => ({ ...party, members: party.members.map(member => ({ ...member, online: online(member.player) })) });
  const partyNotify = party => notify(party.members.map(member => member.player), { type: 'PartyUpdated', party: partyView(party) });
  async function partyRoute(actor, path, method, body) {
    let party = partyFor(actor), result = { ok: true };
    if (path === '/v1/party' && method === 'GET') return party ? partyView(party) : null;
    if (path === '/v1/party' && method === 'POST') {
      if (party) fail(409, 'Already in a party');
      party = await mutate(next => {
        if (Object.values(next.parties).some(value => value.members.some(member => member.player === actor))) fail(409, 'Already in a party');
        if (Object.keys(next.parties).length >= 5000 || Object.keys(next.groups).length >= 10_000) fail(409, 'Party capacity reached');
        const group = { id: next.nextGroup++, kind: 'party', name: 'Party', owner: actor, members: [actor], messages: [], read: {} }; next.groups[group.id] = group;
        const value = { id: randomUUID(), leader: actor, settings: { invite_policy: 'leader' }, chat_group_id: group.id, members: [{ player: actor, joined_at: stamp(), state: null }] };
        next.parties[value.id] = value; return value;
      }); partyNotify(party); roster([actor]); return partyView(party);
    }
    if (/^\/v1\/party\/invites\/(incoming|outgoing)$/.test(path) && method === 'GET') {
      const incoming = path.endsWith('/incoming');
      return state.invites.filter(invite => invite.status === 'pending' && (incoming ? invite.recipient : invite.sender) === actor && Date.parse(invite.expires_at) > now());
    }
    if (/^\/v1\/party\/invites\/[^/]+(?:\/(accept|decline))?$/.test(path)) {
      const parts = path.split('/'), invite = state.invites.find(invite => invite.id === parts[4]);
      if (!invite || invite.status !== 'pending' || Date.parse(invite.expires_at) <= now()) fail(404, 'Party invitation expired');
      if (parts[5] === 'accept' && method === 'POST') {
        if (invite.recipient !== actor) fail(403, 'Only the invited player can accept');
        if (party) fail(409, 'Leave the current party first');
        party = await mutate(next => {
          if (Object.values(next.parties).some(value => value.members.some(member => member.player === actor))) fail(409, 'Leave the current party first');
          const current = next.parties[invite.party_id];
          if (!current || current.members.length >= 8 || current.members.some(member => blocked(actor, member.player, next))) fail(409, 'Party unavailable');
          current.members.push({ player: actor, joined_at: stamp(), state: null }); next.groups[current.chat_group_id].members.push(actor);
          next.invites.find(value => value.id === invite.id).status = 'accepted'; return current;
        }); notify([invite.sender, actor], { type: 'PartyInviteUpdated', invite_id: invite.id, status: 'accepted' }); partyNotify(party); roster(party.members.map(member => member.player)); return partyView(party);
      }
      if (parts[5] === 'decline' && method === 'POST' && invite.recipient === actor || parts.length === 5 && method === 'DELETE' && invite.sender === actor) {
        await mutate(next => { next.invites.find(value => value.id === invite.id).status = 'declined'; }); notify([invite.sender, invite.recipient], { type: 'PartyInviteUpdated', invite_id: invite.id, status: 'declined' }); return result;
      } fail(403, 'Party invitation belongs to another player');
    }
    if (!party) fail(404, 'Join a party first');
    if (path === '/v1/party/invites' && method === 'POST') {
      const player = id(body.player);
      if (party.leader !== actor || !friends(actor, player)) fail(403, 'The party leader can invite mutual friends');
      const invite = { id: randomUUID(), party_id: party.id, sender: actor, recipient: player, status: 'pending', created_at: stamp(), expires_at: new Date(now() + 300_000).toISOString() };
      await mutate(next => { next.invites = next.invites.filter(value => Date.parse(value.expires_at) > now()); if (next.invites.length >= 10_000) fail(409, 'Invitation limit reached'); next.invites.push(invite); });
      notify([player], { type: 'PartyInviteReceived', invite }); return invite;
    }
    const leaving = path === '/v1/party/leave' && method === 'POST';
    const disband = path === '/v1/party' && method === 'DELETE';
    const kicking = /^\/v1\/party\/members\/[^/]+$/.test(path) && method === 'DELETE';
    if (leaving || disband || kicking) {
      if (!leaving && party.leader !== actor) fail(403, 'Only the party leader can do this');
      const target = kicking ? id(path.split('/').at(-1)) : actor, former = party.members.map(member => member.player);
      if (!former.includes(target)) fail(404, 'Party member not found');
      await mutate(next => {
        const current = next.parties[party.id];
        current.members = disband ? [] : current.members.filter(member => member.player !== target);
        if (!current.members.length) { delete next.groups[current.chat_group_id]; delete next.parties[current.id]; }
        else { if (current.leader === target) current.leader = current.members[0].player; next.groups[current.chat_group_id].members = current.members.map(member => member.player); }
      });
      for (const player of former) {
        const current = partyFor(player); notify([player], current ? { type: 'PartyUpdated', party: partyView(current) } : { type: 'PartyLeft', party_id: party.id, reason: disband ? 'disbanded' : kicking ? 'kicked' : 'left' });
      } roster(former); return result;
    }
    if (path === '/v1/party/leader' && method === 'POST') {
      const player = id(body.player);
      if (party.leader !== actor || !party.members.some(member => member.player === player)) fail(403, 'Choose a party member');
      await mutate(next => { next.parties[party.id].leader = player; }); party = partyFor(actor); partyNotify(party); return partyView(party);
    }
    fail(404, 'Party route not found');
  }

  function visible(viewer, player) {
    return viewer === player || friends(viewer, player) || !blocked(viewer, player) && Object.values(state.groups).some(group => group.kind !== 'dm' && group.members.includes(viewer) && group.members.includes(player));
  }
  function publishPresence(player) {
    for (const [viewer, connections] of sockets) for (const socket of connections) {
      if (socket.watched.has(player) && socket.readyState === 1) {
        if (socket.bufferedAmount > 128_000) { socket.terminate(); continue; }
        const allowed = visible(viewer, player);
        socket.send(JSON.stringify({ type: 'PlayerPresence', player, online: allowed && online(player) }));
        if (!allowed) socket.watched.delete(player);
      }
    }
  }
  const websocket = new WebSocketServer({ noServer: true, maxPayload: 8192, perMessageDeflate: false });
  function attach(server) {
    server.on('upgrade', (request, socket, head) => {
      try {
        if (request.url !== '/websocket' || request.headers.origin) fail(403, 'Unsupported websocket origin');
        const session = authorize(request);
        if ((sockets.get(session.uuid)?.size ?? 0) >= 3 || websocket.clients.size >= 2000) fail(429, 'Too many chat connections');
        websocket.handleUpgrade(request, socket, head, connection => {
          const actor = session.uuid;
          if (!sockets.has(actor)) sockets.set(actor, new Set()); sockets.get(actor).add(connection);
          connection.watched = new Set(); connection.alive = true;
          connection.on('error', () => connection.terminate());
          connection.on('pong', () => { connection.alive = true; });
          connection.on('close', () => { sockets.get(actor)?.delete(connection); if (!sockets.get(actor)?.size) sockets.delete(actor); publishPresence(actor); });
          const expiry = setTimeout(() => connection.close(1008, 'Session expired'), Math.max(1, session.expiresAt - now())); expiry.unref();
          connection.on('close', () => clearTimeout(expiry));
          connection.on('message', bytes => {
            try {
              rate('socket:' + actor, 120);
              const packet = JSON.parse(bytes.toString());
              if (!['SubscribePlayers', 'UnsubscribePlayers'].includes(packet.type) || !Array.isArray(packet.players) || packet.players.length > 64) fail(400, 'Invalid subscription');
              for (const player of packet.players.map(id)) {
                if (packet.type === 'UnsubscribePlayers') connection.watched.delete(player);
                else if (connection.watched.size < 512 && visible(actor, player)) connection.watched.add(player);
              }
              connection.send(JSON.stringify({ type: 'SubscriptionSnapshot', users: [...connection.watched].filter(player => visible(actor, player) && online(player)) }));
            } catch { connection.close(1008, 'Invalid chat subscription'); }
          }); publishPresence(actor);
        });
      } catch (error) { socket.end(`HTTP/1.1 ${error.status ?? 401} Unauthorized\r\nConnection: close\r\n\r\n`); }
    });
    const heartbeat = setInterval(() => {
      for (const connection of websocket.clients) {
        if (!connection.alive || connection.bufferedAmount > 128_000) connection.terminate();
        else { connection.alive = false; connection.ping(); }
      }
      for (const [key, value] of rates) if (now() - value.start >= 60_000) rates.delete(key);
    }, 30_000); heartbeat.unref();
    server.on('close', () => { clearInterval(heartbeat); for (const connection of websocket.clients) connection.terminate(); websocket.close(); });
  }
  return { route, attach, flush: () => queue };
}
