import test from 'node:test';
import assert from 'node:assert/strict';
import { randomBytes, randomUUID } from 'node:crypto';
import { mkdtemp, readFile, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { once } from 'node:events';
import { WebSocket } from 'ws';
import { createService } from '../server.mjs';

const A = '11111111-1111-4111-8111-111111111111', B = '22222222-2222-4222-8222-222222222222', C = '33333333-3333-4333-8333-333333333333';
const accounts = { Alice: A, Bob: B, Eve: C };
async function fixture(t, options = {}) {
  const service = await createService({ file: null, rateLimit: 10_000,
    verifySession: async name => accounts[name] ? { id: accounts[name].replaceAll('-', ''), name } : null, ...options });
  await new Promise(resolve => service.server.listen(0, '127.0.0.1', resolve));
  const root = `http://127.0.0.1:${service.server.address().port}`, connections = [];
  let closed = false;
  async function close() {
    if (closed) return; closed = true;
    for (const connection of connections) connection.terminate();
    await service.flush();
    await new Promise(resolve => service.server.close(resolve));
  }
  t.after(close);
  const request = async (path, token, method = 'GET', body) => {
    const response = await fetch(root + path, { method, headers: { ...(token ? { Authorization: `Bearer ${token}` } : {}), ...(body === undefined ? {} : { 'Content-Type': 'application/json' }) }, ...(body === undefined ? {} : { body: JSON.stringify(body) }) });
    return { status: response.status, body: response.status === 204 ? null : await response.json() };
  };
  async function login(name) {
    const proof = randomBytes(20).toString('hex');
    const result = await request(`/account/login?username=${name}&server_id=${proof}`, null, 'POST');
    assert.equal(result.status, 200); return result.body.token;
  }
  async function friends(alice, bob, other = B) {
    const pending = await request(`/social/requests/${other}`, alice, 'POST'); assert.equal(pending.status, 200);
    const accepted = await request(`/social/requests/${pending.body.id}/accept`, bob, 'POST'); assert.equal(accepted.status, 200);
  }
  async function socket(token) {
    const value = new WebSocket(root.replace('http:', 'ws:') + '/websocket', { headers: { Authorization: `Bearer ${token}` } });
    connections.push(value); value.packets = [];
    value.on('message', data => value.packets.push(JSON.parse(data.toString())));
    await once(value, 'open'); return value;
  }
  return { request, login, friends, socket, close, root };
}
async function waitPacket(socket, match) {
  const deadline = Date.now() + 2500;
  while (Date.now() < deadline) {
    const found = socket.packets.find(match); if (found) return found;
    await new Promise(resolve => setTimeout(resolve, 10));
  }
  assert.fail('Expected live chat packet did not arrive');
}

test('launcher chat requires a verified Minecraft proof, rejects replay and preserves the existing health service', async t => {
  const f = await fixture(t);
  assert.equal((await f.request('/health')).body.capabilities.includes('launcherChat'), true);
  for (const path of ['/groups', '/social/friends', '/account/status']) assert.equal((await f.request(path)).status, 401);
  const proof = 'a'.repeat(40), path = `/account/login?username=Alice&server_id=${proof}`;
  assert.equal((await f.request(path, null, 'POST')).status, 200);
  assert.equal((await f.request(path, null, 'POST')).status, 401);
  assert.equal((await f.request('/account/login?username=Forged&server_id=' + 'b'.repeat(40), null, 'POST')).status, 401);
  assert.equal((await f.request('/account/login?username=Alice&server_id=invalid', null, 'POST')).status, 400);
});

test('mutual friends exchange persistent DMs, idempotent messages and authenticated live edits without leaking to a third account', async t => {
  const f = await fixture(t), alice = await f.login('Alice'), bob = await f.login('Bob'), eve = await f.login('Eve');
  assert.equal((await f.request(`/groups/dm/${B}`, alice, 'POST')).status, 403);
  await f.friends(alice, bob);
  const bobSocket = await f.socket(bob), eveSocket = await f.socket(eve);
  const rooms = await Promise.all([f.request(`/groups/dm/${B}`, alice, 'POST'), f.request(`/groups/dm/${B}`, alice, 'POST')]);
  assert.equal(rooms[0].body.id, rooms[1].body.id);
  const group = rooms[0].body.id, route = `/groups/${group}/messages`, body = { content: 'Private fixture message', idempotency_key: randomUUID() };
  const sent = await f.request(route, alice, 'POST', body); assert.equal(sent.status, 200);
  assert.equal((await f.request(route, alice, 'POST', body)).body.id, sent.body.id);
  assert.equal((await f.request(route, alice, 'POST', { ...body, content: 'Changed replay' })).status, 409);
  await waitPacket(bobSocket, packet => packet.type === 'GroupMessageReceived' && packet.content === body.content);
  assert.equal(eveSocket.packets.some(packet => packet.type === 'GroupMessageReceived'), false);
  assert.equal((await f.request('/groups', eve)).body.length, 0);
  assert.equal((await f.request(route, eve)).status, 403);
  assert.equal((await f.request(`${route}/${sent.body.id}`, bob, 'PATCH', { content: 'Forged edit' })).status, 403);
  assert.equal((await f.request(`${route}/${sent.body.id}`, alice, 'PATCH', { content: 'Edited fixture' })).status, 200);
  await waitPacket(bobSocket, packet => packet.type === 'GroupMessageEdited');
  assert.equal((await f.request(route, bob)).body[0].content, 'Edited fixture');
  assert.equal((await f.request(`/groups/${group}/read/${sent.body.id}`, bob, 'POST')).status, 200);
  assert.equal((await f.request('/groups', bob)).body[0].unread, false);
  assert.equal((await f.request(`${route}/${sent.body.id}`, alice, 'DELETE')).status, 200);
  await waitPacket(bobSocket, packet => packet.type === 'GroupMessageDeleted');
  assert.equal((await f.request(route, bob)).body.length, 0);
});

test('groups enforce consent through mutual friends, transfer ownership on leave and stop history and live access immediately', async t => {
  const f = await fixture(t), alice = await f.login('Alice'), bob = await f.login('Bob'), eve = await f.login('Eve');
  await f.friends(alice, bob);
  const forbidden = await f.request('/groups', alice, 'POST', { name: 'Friends', members: [B, C] }); assert.equal(forbidden.status, 403);
  const created = await f.request('/groups', alice, 'POST', { name: 'Friends', members: [B] }); assert.equal(created.status, 200);
  const group = created.body.id, socket = await f.socket(alice);
  assert.equal((await f.request(`/groups/${group}/members/${A}`, bob, 'DELETE')).status, 403);
  assert.equal((await f.request(`/groups/${group}/members/${A}`, alice, 'DELETE')).status, 200);
  assert.equal((await f.request(`/groups/${group}/members/${A}`, alice, 'DELETE')).status, 200);
  assert.equal((await f.request('/groups', alice)).body.length, 0);
  assert.equal((await f.request(`/groups/${group}/messages`, alice)).status, 403);
  const sent = await f.request(`/groups/${group}/messages`, bob, 'POST', { content: 'After leave', idempotency_key: randomUUID() }); assert.equal(sent.status, 200);
  await new Promise(resolve => setTimeout(resolve, 40));
  assert.equal(socket.packets.some(packet => packet.type === 'GroupMessageReceived'), false);
  await f.friends(bob, eve, C);
  assert.equal((await f.request(`/groups/${group}/members/${C}`, bob, 'POST')).status, 200);
  assert.equal((await f.request(`/groups/${group}/members/${B}`, bob, 'DELETE')).status, 200);
  assert.equal((await f.request(`/groups/${group}/members/${C}`, eve, 'DELETE')).status, 200);
  assert.equal((await f.request('/groups', eve)).body.length, 0);
});

test('friend request ownership, blocks, private presence and invalid bounds are enforced', async t => {
  const f = await fixture(t), alice = await f.login('Alice'), bob = await f.login('Bob'), eve = await f.login('Eve');
  const pending = await f.request(`/social/requests/${B}`, alice, 'POST');
  assert.equal((await f.request(`/social/requests/${pending.body.id}/accept`, eve, 'POST')).status, 404);
  assert.equal((await f.request(`/social/requests/${pending.body.id}/accept`, alice, 'POST')).status, 403);
  assert.equal((await f.request(`/social/requests/${pending.body.id}/accept`, bob, 'POST')).status, 200);
  const as = await f.socket(alice), bs = await f.socket(bob), es = await f.socket(eve);
  as.send(JSON.stringify({ type: 'SubscribePlayers', players: [B] }));
  es.send(JSON.stringify({ type: 'SubscribePlayers', players: [B] }));
  assert.deepEqual((await waitPacket(as, packet => packet.type === 'SubscriptionSnapshot')).users, [B]);
  assert.deepEqual((await waitPacket(es, packet => packet.type === 'SubscriptionSnapshot')).users, []);
  assert.equal((await f.request('/account/status', bob, 'PUT', { status: 'offline' })).status, 200);
  await waitPacket(as, packet => packet.type === 'PlayerPresence' && packet.player === B && !packet.online);
  const group = (await f.request(`/groups/dm/${B}`, alice, 'POST')).body.id;
  assert.equal((await f.request(`/groups/${group}/messages?limit=201`, bob)).status, 400);
  assert.equal((await f.request(`/groups/${group}/messages`, alice, 'POST', { content: 'x'.repeat(513), idempotency_key: randomUUID() })).status, 422);
  assert.equal((await f.request(`/social/blocked/${A}`, bob, 'POST')).status, 200);
  assert.equal((await f.request(`/groups/${group}/messages`, alice, 'POST', { content: 'Blocked message', idempotency_key: randomUUID() })).status, 403);
  assert.equal((await f.request('/social/friends', alice)).body.length, 0);
  assert.equal((await f.request('/social/blocked', bob)).body[0].player, A);
  bs.close();
});

test('history and membership survive restart while tokens do not, and corrupt storage is preserved', async t => {
  const root = await mkdtemp(join(tmpdir(), 'badlion-launcher-chat-')), file = join(root, 'profiles.json');
  const f = await fixture(t, { file }), alice = await f.login('Alice'), bob = await f.login('Bob');
  await f.friends(alice, bob);
  const group = (await f.request(`/groups/dm/${B}`, alice, 'POST')).body.id;
  await f.request(`/groups/${group}/messages`, alice, 'POST', { content: 'Persistent fixture', idempotency_key: randomUUID() });
  await f.close();
  const disk = await readFile(join(root, 'launcher-social.json'), 'utf8');
  assert.equal(disk.includes(alice), false); assert.equal(disk.includes(bob), false);
  const restarted = await fixture(t, { file });
  assert.equal((await restarted.request('/groups', alice)).status, 401);
  const renewed = await restarted.login('Bob');
  assert.equal((await restarted.request(`/groups/${group}/messages`, renewed)).body[0].content, 'Persistent fixture');
  await restarted.close();
  await writeFile(join(root, 'launcher-social.json'), 'broken storage');
  await assert.rejects(() => createService({ file }));
  assert.equal(await readFile(join(root, 'launcher-social.json'), 'utf8'), 'broken storage');
});

test('party invitations require acceptance, keep a separate chat and remain compatible with the launcher controls', async t => {
  const f = await fixture(t), alice = await f.login('Alice'), bob = await f.login('Bob'), eve = await f.login('Eve');
  await f.friends(alice, bob);
  const outcomes = await Promise.all([f.request('/v1/party', alice, 'POST'), f.request('/v1/party', alice, 'POST')]);
  assert.deepEqual(outcomes.map(result => result.status).sort(), [200, 409]);
  const party = (await f.request('/v1/party', alice)).body;
  const invite = await f.request('/v1/party/invites', alice, 'POST', { player: B }); assert.equal(invite.status, 200);
  assert.equal((await f.request(`/v1/party/invites/${invite.body.id}/accept`, eve, 'POST', {})).status, 403);
  assert.equal((await f.request(`/v1/party/invites/${invite.body.id}/accept`, bob, 'POST', {})).status, 200);
  assert.equal((await f.request('/groups', bob)).body[0].kind, 'party');
  assert.equal((await f.request(`/groups/${party.chat_group_id}/members/${B}`, bob, 'DELETE')).status, 403);
  assert.equal((await f.request('/v1/party/leader', bob, 'POST', { player: B })).status, 403);
  assert.equal((await f.request('/v1/party/leader', alice, 'POST', { player: B })).status, 200);
  assert.equal((await f.request('/v1/party/leave', alice, 'POST')).status, 200);
  assert.equal((await f.request('/v1/party', alice)).body, null);
  assert.equal((await f.request('/v1/party', bob, 'DELETE')).status, 200);
  assert.equal((await f.request('/groups', bob)).body.length, 0);
});
