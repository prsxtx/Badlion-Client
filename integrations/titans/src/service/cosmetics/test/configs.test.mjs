import test from 'node:test';
import assert from 'node:assert/strict';
import { once } from 'node:events';
import { mkdtemp, mkdir, rmdir, readFile, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { createService } from '../server.mjs';
import { createConfigs, cleanConfig } from '../configs.mjs';
const schema = JSON.parse(await readFile(new URL('../config-schema.json', import.meta.url), 'utf8'));
const moduleId = Object.keys(schema).find(k => schema[k].part === 'MODULES');
const A = '11111111-1111-4111-8111-111111111111', B = '22222222-2222-4222-8222-222222222222';
const selection = () => ({ format: 1, version: 2, minecraft: '26.2', client: '1.2.0+configs', parts: ['MODULES'], modules: { [moduleId]: { enabled: true, settings: {} } } });
const upload = visibility => ({ name: 'Survival', description: 'My shared config', tags: ['survival', 'hud'], visibility, config: selection(), author: 'Impersonated', official: true, owner: B, token: 'must-not-be-stored' });
async function fixture(t, options = {}) {
  const service = await createService({ file: null, verifySession: async name => name === 'AdinAlice' ? { id: A, name } : name === 'AdinBob' ? { id: B, name } : null, ...options });
  service.server.listen(0, '127.0.0.1'); await once(service.server, 'listening');
  t.after(async () => { await new Promise(resolve => { service.server.close(resolve); service.server.closeIdleConnections(); }); await service.flush(); });
  const endpoint = `http://127.0.0.1:${service.server.address().port}`;
  const request = async (path, body, token, method = 'POST') => {
    const response = await fetch(endpoint + path, { method, headers: { ...(body === undefined ? {} : { 'Content-Type': 'application/json' }), ...(token ? { Authorization: `Bearer ${token}` } : {}) }, body: body === undefined ? undefined : JSON.stringify(body) });
    return { status: response.status, body: await response.json() };
  };
  const login = async (uuid = A, name = 'AdinAlice') => {
    const challenge = await request('/v1/auth/challenge', { uuid, name });
    return (await request('/v1/auth/verify', { challengeId: challenge.body.challengeId })).body.token;
  };
  return { ...service, request, login };
}

test('community upload is discoverable and loadable by another player, with verified attribution', async t => {
  const f = await fixture(t), alice = await f.login(), bob = await f.login(B, 'AdinBob');
  assert.equal((await f.request('/v1/configs', upload('public'))).status, 401);
  const saved = await f.request('/v1/configs', upload('public'), alice); assert.equal(saved.status, 200);
  assert.match(saved.body.code, /^TITANS-[A-Z0-9]{8}$/); assert.equal(saved.body.author, 'AdinAlice'); assert.equal(saved.body.official, false); assert.equal(saved.body.mine, true);
  const list = await f.request('/v1/configs/list', { view: 'public', query: 'survival' });
  assert.ok(list.body.entries.some(e => e.code === saved.body.code)); assert.equal(list.body.entries[0].config, undefined);
  const read = await f.request(`/v1/configs/${saved.body.code}`, undefined, bob, 'GET');
  assert.deepEqual(read.body.config, selection()); assert.equal(read.body.mine, false);
  assert.equal((await f.request(`/v1/configs/${saved.body.code}/download`, {}, bob)).status, 200);
  assert.equal((await f.request(`/v1/configs/${saved.body.code}`, undefined, undefined, 'GET')).body.downloads, 1);
});
test('private configs cannot be listed, read, changed, deleted or inspected through history by another account', async t => {
  const f = await fixture(t), alice = await f.login(), bob = await f.login(B, 'AdinBob');
  const saved = await f.request('/v1/configs', upload('private'), alice), code = saved.body.code;
  assert.equal((await f.request('/v1/configs/list', { view: 'public', query: 'My shared config' })).body.entries.length, 0);
  assert.equal((await f.request('/v1/configs/list', { view: 'mine' }, bob)).body.entries.length, 0);
  assert.equal((await f.request('/v1/configs/list', { view: 'mine' })).status, 401);
  assert.equal((await f.request(`/v1/configs/${code}`, undefined, undefined, 'GET')).status, 404);
  for (const [method, suffix, body] of [['GET', '', undefined], ['GET', '/history', undefined], ['PUT', '', { ...upload('public'), expectedRevision: 1 }], ['DELETE', '', { expectedRevision: 1 }]]) assert.equal((await f.request(`/v1/configs/${code}${suffix}`, body, bob, method)).status, 404);
  assert.equal((await f.request(`/v1/configs/${code}`, undefined, alice, 'GET')).status, 200);
});
test('cloud version conflicts, history restore, privacy changes and deletion', async t => {
  const f = await fixture(t), alice = await f.login();
  const saved = await f.request('/v1/configs', upload('private'), alice), code = saved.body.code;
  const update = { ...upload('public'), expectedRevision: 1, name: 'Public revision' };
  const race = await Promise.all([f.request(`/v1/configs/${code}`, update, alice, 'PUT'), f.request(`/v1/configs/${code}`, update, alice, 'PUT')]);
  assert.deepEqual(race.map(r => r.status).sort(), [200, 409]);
  assert.equal((await f.request(`/v1/configs/${code}/history`, undefined, alice, 'GET')).body.entries[0].revision, 1);
  assert.equal((await f.request(`/v1/configs/${code}/revisions/1`, undefined, alice, 'GET')).body.name, 'Survival');
  assert.equal((await f.request(`/v1/configs/${code}/history`, undefined, undefined, 'GET')).status, 401);
  assert.equal((await f.request(`/v1/configs/${code}`, { ...upload('private'), expectedRevision: 2 }, alice, 'PUT')).status, 200);
  assert.equal((await f.request(`/v1/configs/${code}`, undefined, undefined, 'GET')).status, 404);
  assert.equal((await f.request(`/v1/configs/${code}`, { expectedRevision: 2 }, alice, 'DELETE')).status, 409);
  assert.equal((await f.request(`/v1/configs/${code}`, { expectedRevision: 3 }, alice, 'DELETE')).status, 200);
  assert.equal((await f.request(`/v1/configs/${code}`, undefined, alice, 'GET')).status, 404);
});
test('official templates cannot be impersonated, overwritten or deleted by users', async t => {
  const f = await fixture(t), alice = await f.login();
  const list = await f.request('/v1/configs/list', { view: 'public', query: 'official' });
  assert.equal(list.body.entries.length, 3);
  for (const entry of list.body.entries) { assert.equal(entry.author, 'Titans Development'); assert.equal(entry.official, true); assert.equal(entry.minecraft, '26.2'); }
  const code = list.body.entries[0].code;
  assert.equal((await f.request(`/v1/configs/${code}`, { ...upload('public'), expectedRevision: 1 }, alice, 'PUT')).status, 404);
  assert.equal((await f.request(`/v1/configs/${code}`, { expectedRevision: 1 }, alice, 'DELETE')).status, 404);
});
test('strict schema excludes arbitrary settings, text fields, personal module toggles, secrets, paths and incompatible versions', async t => {
  const f = await fixture(t), alice = await f.login();
  const candidates = [
    { ...selection(), minecraft: '1.8.9' }, { ...selection(), format: 2 }, { ...selection(), parts: ['EXECUTE'] }, { ...selection(), parts: [] },
    { ...selection(), modules: { '../file': { enabled: true, settings: {} } } },
    { ...selection(), modules: { friendNetwork: { enabled: true, settings: {} } } },
    { ...selection(), modules: { [moduleId]: { enabled: true, settings: { token: 'secret' } } } },
    { ...selection(), modules: { [moduleId]: { enabled: 'true', settings: {} } } }
  ];
  for (const config of candidates) assert.equal((await f.request('/v1/configs', { ...upload('public'), config }, alice)).status, 422);
  const boolModule = Object.keys(schema).find(k => Object.values(schema[k].types ?? {}).includes('BoolSetting'));
  const setting = Object.keys(schema[boolModule].types).find(k => schema[boolModule].types[k] === 'BoolSetting');
  const bad = { ...selection(), parts: [schema[boolModule].part], modules: { [boolModule]: { enabled: true, settings: { [setting]: {} } } } };
  assert.equal((await f.request('/v1/configs', { ...upload('public'), config: bad }, alice)).status, 422);
  const clean = cleanConfig({ ...selection(), token: 'secret', accounts: [{ password: 'secret' }] }, schema);
  assert.equal(JSON.stringify(clean).includes('secret'), false);
  assert.equal((await f.request('/v1/configs', { ...upload('public'), padding: 'x'.repeat(257_000) }, alice)).status, 413);
});
test('config pagination, tags, sorting and request bounds', async t => {
  const f = await fixture(t), token = await f.login();
  for (const name of ['Zebra', 'Alpha', 'Gamma']) assert.equal((await f.request('/v1/configs', { ...upload('public'), name }, token)).status, 200);
  const first = await f.request('/v1/configs/list', { view: 'public', query: 'My shared config', sort: 'name', limit: 2 });
  assert.deepEqual(first.body.entries.map(e => e.name), ['Alpha', 'Gamma']); assert.equal(first.body.total, 3);
  assert.equal((await f.request('/v1/configs/list', { view: 'public', query: 'survival', offset: 2, limit: 2 })).body.entries.length >= 1, true);
  for (const input of [{ offset: -1 }, { limit: 31 }, { sort: 'sql' }]) assert.equal((await f.request('/v1/configs/list', { view: 'public', ...input })).status, 400);
});
test('config persistence, restart, secret stripping and rollback on storage failure', async t => {
  const directory = await mkdtemp(join(tmpdir(), 'titans-config-test-')), configFile = join(directory, 'configs.json');
  const f = await fixture(t, { configFile }), token = await f.login();
  const saved = await f.request('/v1/configs', upload('public'), token); await f.flush();
  const raw = await readFile(configFile, 'utf8'); assert.equal(raw.includes(token), false); assert.equal(raw.includes('must-not-be-stored'), false); assert.equal(raw.includes('Impersonated'), false);
  const reopened = await fixture(t, { configFile }); assert.equal((await reopened.request(`/v1/configs/${saved.body.code}`, undefined, undefined, 'GET')).body.name, 'Survival');
  const blocked = join(directory, 'blocked'); await mkdir(blocked);
  const broken = await fixture(t, { configFile: join(blocked, 'configs.json') });
  // Fail storage after initialization. Reading through an already blocked parent
  // reports ENOENT on Windows and ENOTDIR on Linux; neither is the write under test.
  await rmdir(blocked); await writeFile(blocked, 'not a directory');
  const brokenToken = await broken.login();
  assert.equal((await broken.request('/v1/configs', upload('public'), brokenToken)).status, 503);
  assert.equal((await broken.request('/v1/configs/list', { view: 'mine' }, brokenToken)).body.entries.length, 0);
  const corrupt = join(directory, 'corrupt.json'); await writeFile(corrupt, 'not json');
  await assert.rejects(createConfigs({ file: corrupt, schema })); assert.equal(await readFile(corrupt, 'utf8'), 'not json');
  const store = await createConfigs({ file: join(directory, 'late-blocked', 'configs.json'), schema }); await writeFile(join(directory, 'late-blocked'), 'blocked');
  await assert.rejects(store.create(upload('public'), A, 'AdinAlice'));
  assert.equal(store.list({ view: 'mine' }, A).entries.length, 0);
});
test('per-account write rate and cloud quotas are enforced', async () => {
  let time = Date.now(); const store = await createConfigs({ schema, now: () => time });
  for (let i = 0; i < 20; i++) await store.create(upload('private'), A, 'AdinAlice');
  await assert.rejects(store.create(upload('private'), A, 'AdinAlice'), e => e.status === 429);
  for (let i = 20; i < 50; i++) { time += 60_001; await store.create(upload('private'), A, 'AdinAlice'); }
  time += 60_001; await assert.rejects(store.create(upload('private'), A, 'AdinAlice'), e => e.status === 409);
});
