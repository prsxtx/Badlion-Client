import test from 'node:test';
import assert from 'node:assert/strict';
import { createHash } from 'node:crypto';
import { mkdtemp, readFile, writeFile, mkdir } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { once } from 'node:events';
import { createService } from '../server.mjs';
import { createRanks } from '../ranks.mjs';
import { cleanHologram } from '../holograms.mjs';
import { cleanConfig } from '../configs.mjs';
import {NEW_YEAR_RELEASE} from '../seasonal.mjs';

const A = '11111111-1111-4111-8111-111111111111', B = '22222222-2222-4222-8222-222222222222';
const selection = { cape: 'collection/neon_skyline', shield: 'ruby_heart', shieldSize: 125 };
const publicSelection = value => ({ ...value, rank: 'user', rankExpiresAt: null });

test('BAC dashboard pairing, private history and live rank revocation', async t => {
  const bot = 'bac-fixture-key-'.repeat(3), admin = 'rank-fixture-key-'.repeat(3);
  const actor = '123456789012345678';
  let time = Date.now();
  const f = await fixture(t, { adminKey: admin, now: () => time, bacOptions: { key: bot, staff: { [actor]: A } } });
  const alice = (await f.login()).body.token;
  const bob = (await f.login(B, 'AdinBob')).body.token;
  const rank = value => f.request('/v1/admin/rank',
    { uuid: A, name: 'AdinAlice', rank: value, durationSeconds: null, actor }, admin, 'PUT');
  const issue = token => f.request('/v1/bac/staff-code', {}, token);
  const prefix = '/v1/bac/staff/';
  const browser = async (path, body, cookie, dashboardHeader = true) => {
    const headers = {};
    if (cookie) headers.Cookie = cookie;
    if (body !== undefined) {
      headers['Content-Type'] = 'application/json';
      if (dashboardHeader) headers['X-BAC-Staff'] = '1';
    }
    return fetch(f.endpoint + prefix + path,
      { headers, method: body === undefined ? 'GET' : 'POST', body: JSON.stringify(body) });
  };
  assert.equal((await browser('overview')).status, 401);
  const landing = await browser('');
  assert.equal(landing.status, 200);
  assert.match(landing.headers.get('content-security-policy'), /frame-ancestors 'none'/);
  assert.equal((await issue(alice)).status, 403);
  assert.equal((await rank('admin')).status, 200);
  const signedIn = await issue(alice);
  assert.equal(signedIn.status, 201);
  const { code } = signedIn.body;
  assert.equal((await browser('session', { code }, undefined, false)).status, 403);
  const session = await browser('session', { code });
  assert.equal(session.status, 201);
  const header = session.headers.get('set-cookie');
  assert.match(header, /HttpOnly; Secure; SameSite=Strict/);
  const cookie = header.split(';')[0];
  assert.equal((await browser('session', { code })).status, 401);
  const banned = await f.request('/v1/admin/bac', {
    uuid: B, actor, action: 'ban', name: 'AdinBob', reason: 'Internal reason',
  }, bot);
  const { caseId } = banned.body;
  assert.equal((await f.request('/v1/bac/appeals', { message: 'Appeal material' }, bob)).status, 201);
  const overview = await (await browser('overview', undefined, cookie)).json();
  assert.equal(overview.activeBans, 1);
  assert.equal(overview.pendingAppeals, 1);
  assert.doesNotMatch(JSON.stringify(overview), /Internal reason|Appeal material/);
  const details = await (await browser(`case/${caseId}`, undefined, cookie)).json();
  assert.equal(details.events[0].reason, 'Internal reason');
  assert.equal((await browser('annotation', { caseId, action: 'note', message: 'Reviewed' }, cookie)).status, 201);
  const decision = { caseId, action: 'appeal-denied', message: 'Reviewed twice' };
  assert.equal((await browser('annotation', decision, cookie)).status, 201);
  assert.equal((await browser('annotation', decision, cookie)).status, 409);
  assert.equal((await browser('case/' + caseId)).status, 401);
  assert.equal((await rank('user')).status, 200);
  assert.equal((await browser('overview', undefined, cookie)).status, 403);
  assert.equal((await rank('owner')).status, 200);
  const expiring = (await issue(alice)).body.code;
  time += 121_000;
  assert.equal((await browser('session', { code: expiring })).status, 401);
  assert.equal((await browser('sign-out', {}, cookie)).status, 200);
  assert.equal((await browser('overview', undefined, cookie)).status, 401);
});

test('only the linked Launcher staff member can change public BAC bans', async t => {
  const bot = 'bac-fixture-key-'.repeat(3), admin = 'rank-fixture-key-'.repeat(3);
  const discord = '123456789012345678';
  const notices = [];
  const f = await fixture(t, { adminKey: admin, bacOptions: {
    key: bot, staff: { [discord]: A }, webhook: `https://discord.com/api/webhooks/${discord}/${'w'.repeat(36)}`,
    fetcher: async (_url, request) => {
      notices.push(JSON.parse(request.body));
      return new Response(null, { status: 204 });
    },
  } });
  const moderate = (input, token = bot) => f.request('/v1/admin/bac', { uuid: B, actor: discord, ...input }, token);
  const rank = value => f.request('/v1/admin/rank', { uuid: A, name: 'AdinAlice', rank: value,
    durationSeconds: null, actor: discord }, admin, 'PUT');
  const input = { action: 'ban', name: 'AdinBob', reason: 'Reviewed test match' };
  assert.equal((await moderate(input, admin)).status, 401);
  assert.equal((await moderate(input)).status, 403);
  assert.equal((await rank('admin')).status, 200);
  assert.equal((await moderate({ ...input, actor: '987654321098765432' })).status, 403);
  const result = await moderate(input);
  assert.equal(result.status, 200);
  assert.match(result.body.caseId, /^[0-9a-f-]{36}$/);
  const found = await moderate({ action: 'case', caseId: result.body.caseId });
  assert.equal(found.body.events[0].reason, input.reason);
  assert.equal((await moderate(input)).status, 409);
  const publicPage = await f.request('/v1/bac/bans?page=1', undefined, undefined, 'GET');
  assert.equal(publicPage.body.total, 1);
  assert.deepEqual(Object.keys(publicPage.body.bans[0]).sort(), ['createdAt', 'expiresAt', 'name', 'uuid']);
  assert.equal(await (await fetch(f.endpoint + '/v1/bac/blocklist')).text(), B);
  assert.equal(notices.length, 1);
  assert.deepEqual(notices[0].allowed_mentions, { parse: [] });
  assert.ok(!JSON.stringify(notices[0]).includes(input.reason));
  const alice = (await f.login()).body.token;
  const bob = (await f.login(B, 'AdinBob')).body.token;
  const appeal = (token, body = { message: 'Please review this test case' }) => f.request('/v1/bac/appeals', body, token);
  assert.equal((await appeal(undefined)).status, 401);
  assert.equal((await appeal(alice, { message: 'Wrong account', uuid: B })).status, 409);
  assert.equal((await appeal(bob)).body.caseId, result.body.caseId);
  assert.equal((await appeal(bob)).status, 409);
  assert.equal((await moderate({ action: 'case', caseId: result.body.caseId })).body.events[1].action, 'appeal');
  assert.equal((await rank('user')).status, 200);
  assert.equal((await moderate({ action: 'unban' })).status, 403);
  assert.equal((await moderate({ action: 'history' })).status, 403);
  assert.equal((await rank('owner')).status, 200);
  assert.equal((await moderate({ action: 'unban' })).body.active, false);
  assert.equal(await (await fetch(f.endpoint + '/v1/bac/blocklist')).text(), '');
  const second = await moderate(input);
  assert.notEqual(second.body.caseId, result.body.caseId);
  const history = await moderate({ action: 'history' });
  assert.deepEqual(history.body.events.map(event => event.action), ['ban', 'unban', 'appeal', 'ban']);
  assert.equal((await moderate({ action: 'info' })).body.caseId, second.body.caseId);
});

test('BAC links Discord by launcher code and applies timed account and device bans', async t => {
  const bot = 'x'.repeat(48), admin = 'y'.repeat(48), actor = '123456789012345678';
  const third = '33333333-3333-4333-8333-333333333333';
  const device = 'a'.repeat(64), anotherDevice = 'b'.repeat(64), sent = [];
  let time = Date.now();
  const f = await fixture(t, { adminKey: admin, now: () => time,
    verifySession: async name => ({ id: { AdinAlice: A, AdinBob: B, AdinAlt: third }[name], name }), bacOptions: {
    key: bot, deviceKey: 'c'.repeat(64), privateDiscordLog: true,
    webhook: `https://discord.com/api/webhooks/${actor}/${'w'.repeat(36)}`,
    fetcher: async (url, request) => {
      assert.equal(url.searchParams.get('with_components'), 'true');
      sent.push(JSON.parse(request.body));
      return new Response(null, { status: 204 });
    },
  } });
  const alice = (await f.login()).body.token;
  const bob = (await f.login(B, 'AdinBob')).body.token;
  const alt = (await f.login(third, 'AdinAlt')).body.token;
  const moderator = input => f.request('/v1/admin/bac', { uuid: B, actor, ...input }, bot);
  const requestDevice = (token, value) => f.request('/v1/bac/device-check',
    { device: value, platform: 'Windows', architecture: 'x86_64', cores: 8 }, token);
  assert.equal((await f.request('/v1/admin/rank', { uuid: A, name: 'AdinAlice', rank: 'owner',
    durationSeconds: null, actor }, admin, 'PUT')).status, 200);
  const { code } = (await f.request('/v1/bac/staff-code', {}, alice)).body;
  assert.equal((await f.request('/v1/admin/bac', { action: 'link', actor, code }, admin)).status, 401);
  assert.deepEqual((await moderator({ action: 'link', code })).body, { linked: true });
  assert.equal((await moderator({ action: 'link', code })).status, 401);
  assert.equal((await requestDevice(undefined, device)).status, 401);
  assert.equal((await requestDevice(bob, 'raw hardware id')).status, 422);
  assert.deepEqual((await requestDevice(bob, device)).body, { allowed: true });
  const input = { action: 'ban', name: 'AdinBob', reason: 'Reviewed test match' };
  assert.equal((await moderator({ ...input, durationSeconds: 30 })).status, 422);
  const first = await moderator({ ...input, durationSeconds: 3600 });
  assert.equal(first.body.expiresAt, time + 3_600_000);
  assert.equal((await requestDevice(bob, anotherDevice)).body.scope, 'account');
  assert.equal((await requestDevice(alt, device)).body.scope, 'device');
  assert.deepEqual((await requestDevice(alt, anotherDevice)).body, { allowed: true });
  const blocklist = await (await fetch(f.endpoint + '/v1/bac/blocklist')).text();
  assert.equal(blocklist, B);
  const notification = sent[0];
  assert.match(notification.embeds[0].thumbnail.url, new RegExp(B));
  assert.equal(notification.embeds[0].fields.find(field => field.name === 'Grund').value, input.reason);
  assert.match(notification.embeds[0].fields.find(field => field.name === 'PC-Übersicht').value, /8 logische Kerne/);
  assert.equal(notification.components[0].components.length, 2);
  assert.ok(!JSON.stringify(notification).includes(device));
  assert.equal((await moderator({ action: 'unban' })).status, 200);
  assert.deepEqual((await requestDevice(alt, device)).body, { allowed: true });
  const permanent = await moderator({ ...input, durationSeconds: null });
  assert.equal(permanent.body.permanent, true);
  assert.ok(sent.some(notice => notice.embeds[0].title.includes('aufgehoben')));
  assert.equal((await moderator({ action: 'unban' })).status, 200);
  assert.equal((await moderator({ ...input, durationSeconds: 60 })).status, 200);
  time += 60_001;
  assert.deepEqual((await requestDevice(alt, device)).body, { allowed: true });
});

test('client controls require administrator auth and issue reports stay with their owner', async t => {
  const key = 'q'.repeat(32);
  const f = await fixture(t, { adminKey: key });
  const alice = (await f.login()).body.token;
  const bob = (await f.login(B, 'AdinBob')).body.token;
  assert.equal((await f.request('/v1/client-policy', undefined, undefined, 'GET')).status, 401);
  const before = await f.request('/v1/client-policy', undefined, alice, 'GET');
  assert.equal(before.status, 200);
  assert.equal(before.body.permissions.esp, false);
  assert.equal((await f.request('/v1/admin/client-systems', undefined, alice, 'GET')).status, 401);
  const changed = await f.request('/v1/admin/client-systems', { action: 'feature', feature: 'sprays', enabled: false, percent: 0, expectedRevision: 0 }, key, 'PUT');
  assert.equal(changed.status, 200);
  assert.equal((await f.request('/v1/client-policy', undefined, alice, 'GET')).body.features.sprays, false);
  const issue = await f.request('/v1/issues', { title: 'Cape', steps: 'Equip a cape', minecraft: '26.2', clientVersion: '0.1.55' }, alice);
  assert.equal(issue.status, 201);
  assert.equal((await f.request('/v1/issues', undefined, bob, 'GET')).body.issues.length, 0);
  assert.equal((await f.request('/v1/issues', undefined, alice, 'GET')).body.issues[0].id, issue.body.id);
  assert.equal((await f.request('/v1/admin/issues', { id: issue.body.id, status: 'investigating' }, key, 'PUT')).status, 200);
});

test('private sync authenticates the owner, verifies bytes and rejects stale revisions', async t => {
  const directory = await mkdtemp(join(tmpdir(), 'badlion-sync-'));
  const f = await fixture(t, { file: join(directory, 'profiles.json') });
  const alice = (await f.login()).body.token;
  const bob = (await f.login(B, 'AdinBob')).body.token;
  const route = '/v1/private-sync';
  const first = Buffer.from('test profile settings');
  const authorization = token => ({ Authorization: `Bearer ${token}` });
  const upload = (path, method, payload, revision) => fetch(f.endpoint + path, {
    method,
    headers: {
      ...authorization(alice),
      'Content-Type': 'application/octet-stream',
      'X-Badlion-Sync': Buffer.from(JSON.stringify({ meta: { format: 1, kind: 'one_client', name: 'Badlion 1.8.9', mc_version: '1.8.9', mc_loader: 'Ornithe', size: payload.length, sha512: createHash('sha512').update(payload).digest('hex') }, device: 'Test device' })).toString('base64url'),
      ...(revision ? { 'If-Match': `"r${revision}"` } : {}),
    },
    body: payload,
  });
  assert.equal((await fetch(f.endpoint + route)).status, 401);
  const created = await upload(route, 'POST', first);
  assert.equal(created.status, 201);
  const record = await created.json();
  const path = `${route}/${record.id}`;
  assert.equal(record.revision, 1);
  assert.deepEqual(await (await fetch(f.endpoint + route, { headers: authorization(bob) })).json(), []);
  assert.equal((await fetch(f.endpoint + path + '/payload', { headers: authorization(bob) })).status, 404);
  assert.equal((await upload(route, 'POST', first)).status, 409);
  const revised = Buffer.from('updated profile settings');
  assert.equal((await upload(path, 'PUT', revised, 1)).status, 200);
  assert.equal((await upload(path, 'PUT', first, 1)).status, 412);
  const restored = await fetch(f.endpoint + path + '/payload', { headers: authorization(alice) });
  assert.equal(await restored.text(), revised.toString());
});

test('complete sets and bounded pet styling roundtrip while legacy profiles remain supported',async t=>{
  const f=await fixture(t);const alice=await f.login();await f.login(B,'AdinBob');
  const style={petSize:150,petOffset:30,petHeight:-20,petAnimations:false,capeColor:0xAABBCC,shieldColor:0xDDEEFF,petColor:0};
  for(const [set,companion] of [['aurora','aurora_owl'],['netherforge','lava_slime'],['starfall','star_robot'],['sakura','sakura_axolotl']]){
    const profile={cape:`collection/titans_${set}`,shield:`titans_${set}`,shieldSize:100,wardrobe:{companion,style}};
    assert.equal((await f.request('/v1/profile',profile,alice.body.token,'PUT')).status,200);
    const read=(await f.request('/v1/profiles',{uuids:[A]})).body.profiles[A];
    assert.equal(read.cape,profile.cape);assert.equal(read.shield,profile.shield);assert.equal(read.wardrobe.companion,companion);assert.deepEqual(read.wardrobe.style,style);
  }
  for(const invalid of [null,[],{petSize:49},{petSize:151},{petOffset:-1},{petOffset:31},{petHeight:-21},{petHeight:21},{petAnimations:'true'},{capeColor:-1},{shieldColor:16777216},{petColor:1.5},{petSize:'100'}]){
    assert.equal((await f.request('/v1/profile',{...selection,wardrobe:{style:invalid}},alice.body.token,'PUT')).status,422);
  }
  assert.equal((await f.request('/v1/profile',{...selection,wardrobe:{style:{}}},alice.body.token,'PUT')).status,200);
  const defaults=(await f.request('/v1/profiles',{uuids:[A]})).body.profiles[A].wardrobe.style;
  assert.deepEqual(defaults,{petSize:100,petOffset:0,petHeight:0,petAnimations:true,capeColor:0xFFFFFF,shieldColor:0xFFFFFF,petColor:0xFFFFFF});
  assert.equal((await f.request('/v1/profile',selection,alice.body.token,'PUT')).status,200);
  assert.deepEqual((await f.request('/v1/profiles',{uuids:[A]})).body.profiles[A],publicSelection(selection));
});
const ADMIN_KEY = 'a-secret-test-key-with-at-least-32-characters', ACTOR = '123456789012345678';

test('private staff capes and shields enforce viewer and wearer roles with immediate server revocation', async t => {
  const directory = await mkdtemp(join(tmpdir(), 'staff-art-'));
  const png = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVQIHWP4z8DwHwAFgAI/ScLbtAAAAABJRU5ErkJggg==', 'base64');
  const asset = { file: 'fixture.png', sha256: createHash('sha256').update(png).digest('hex') };
  await writeFile(join(directory, 'fixture.png'), png);
  await writeFile(join(directory, 'catalog.json'), JSON.stringify({ format: 1, entries: ['cape','shield'].map(kind => ({ kind, id: 'staff/photo_001', label: 'Photo 01', texture: asset, preview: asset })) }));
  const f = await fixture(t, { adminKey: ADMIN_KEY, staffDirectory: directory });
  const alice = (await f.login()).body.token, bob = (await f.login(B, 'AdinBob')).body.token;
  const exchange = (body, token=alice) => f.request('/v1/staff-cosmetics', body, token);
  const assign = (id, name, rank, durationSeconds=null) => f.request('/v1/admin/rank', { uuid:id, name, rank, actor:ACTOR, durationSeconds }, ADMIN_KEY, 'PUT');
  assert.equal((await exchange({ action:'catalog' }, null)).status, 401);
  for (const rank of ['user','insider','insiderplus','beta','mod','twitch','youtube']) {
    assert.equal((await assign(A,'AdinAlice',rank)).status, 200);
    assert.equal((await exchange({action:'catalog'})).status, 403);
    assert.equal((await exchange({action:'asset',kind:'cape',id:'staff/photo_001',part:'texture'})).status, 403);
    assert.equal((await f.request('/v1/profile',{cape:'staff/photo_001',shield:null},alice,'PUT')).status,403);
  }
  for (const rank of ['admin','srmod','owner','vip']) {
    await assign(A,'AdinAlice',rank);
    assert.equal((await exchange({action:'catalog'})).body.entries.length, 2);
    const artwork = await exchange({action:'asset',kind:'cape',id:'staff/photo_001',part:'texture'});
    assert.equal(artwork.status,200); assert.equal(artwork.body.png,png.toString('base64'));
    assert.equal((await exchange({action:'asset',kind:'cape',id:'../../catalog.json',part:'texture'})).status,404);
    assert.equal((await f.request('/v1/profile',{cape:'staff/photo_001',shield:'staff/photo_001',sizes:{'cape:staff/photo_001':100}},alice,'PUT')).status,200);
    const ordinary=(await f.request('/v1/profiles',{uuids:[A]},bob)).body.profiles[A];
    assert.equal(ordinary.cape,null); assert.equal(ordinary.shield,null);assert.deepEqual(ordinary.sizes,{});
    const activity=(await f.request('/v1/cosmetic-activity',{uuids:[A],cursor:null})).body;
    assert(!JSON.stringify(activity).includes('staff/'));
    assert.equal((await exchange({action:'profiles',uuids:[A]},bob)).status,403);
    await assign(B,'AdinBob','srmod');
    assert.equal((await exchange({action:'profiles',uuids:[A]},bob)).body.profiles[A].cape,'staff/photo_001');
    await assign(A,'AdinAlice','mod');
    assert.deepEqual((await exchange({action:'profiles',uuids:[A]},bob)).body.profiles,{});
    assert.equal((await exchange({action:'asset',kind:'cape',id:'staff/photo_001',part:'texture'})).status,403);
    await assign(B,'AdinBob','user');
  }
  assert(!JSON.stringify((await f.request('/v1/catalog',undefined,undefined,'GET')).body).includes('staff/'));
});

test('new ranks have distinct grants, and beta downloads check the live rank', async t => {
  const directory = await mkdtemp(join(tmpdir(), 'beta-client-'));
  const jar = Buffer.from('beta fixture');
  const digest = createHash('sha256').update(jar).digest('hex');
  await mkdir(join(directory, 'files'));
  await writeFile(join(directory, 'beta.json'), '{"payload":"fixture"}');
  await writeFile(join(directory, 'files', digest + '.jar'), jar);
  let time = 10_000;
  const f = await fixture(t, { adminKey: ADMIN_KEY, betaDirectory: directory, now: () => time });
  const { token } = (await f.login()).body;
  const catalog = '/v1/beta-client/catalog';
  const download = () => fetch(f.endpoint + '/v1/beta-client/' + digest + '.jar', {
    headers: { Authorization: `Bearer ${token}` },
  });
  const rank = (value, durationSeconds = null) => f.request('/v1/admin/rank',
    { uuid: A, name: 'AdinAlice', actor: ACTOR, rank: value, durationSeconds }, ADMIN_KEY, 'PUT');
  const account = () => f.request('/v1/account', undefined, token, 'GET');
  assert.equal((await f.request(catalog, undefined, undefined, 'GET')).status, 401);
  for (const [value, premium, beta] of [
    ['user', false, false], ['insiderplus', true, false], ['vip', true, false],
    ['beta', false, true], ['admin', true, true], ['owner', true, true],
  ]) {
    assert.equal((await rank(value)).status, 200);
    const state = (await account()).body;
    assert.equal(state.rank, value);
    assert.equal(state.premium.eligible, premium);
    assert.equal((await f.request(catalog, undefined, token, 'GET')).status, beta ? 200 : 403);
    const downloaded = await download();
    assert.equal(downloaded.status, beta ? 200 : 403);
    if (beta) assert.deepEqual(Buffer.from(await downloaded.arrayBuffer()), jar);
    else await downloaded.arrayBuffer();
  }
  await rank('vip');
  const dashboard = (await f.request('/v1/premium', { action: 'dashboard' }, token)).body;
  assert.deepEqual(dashboard.owned, ['royal', 'eclipse', 'verdant', 'astral']);
  assert.equal(dashboard.beta, true);
  await rank('beta', 60);
  time += 60_000;
  assert.equal((await f.request(catalog, undefined, token, 'GET')).status, 403);
  assert.equal((await download()).status, 403);
});

test('cosmetic activity delivers short actions independently from wardrobe refreshes', async t => {
  const f = await fixture(t);
  const alice = await f.login();
  const first = await f.request('/v1/cosmetic-activity', { uuids: [A], cursor: null });
  assert.equal(first.status, 200);
  const next = f.request('/v1/cosmetic-activity', { uuids: [A], cursor: first.body.cursor });
  const look = { ...selection, wardrobe: { emote: 'wave', emoteNonce: 1, emoteAge: 0 } };
  assert.equal((await f.request('/v1/profile', look, alice.body.token, 'PUT')).status, 200);
  const event = await next;
  assert.equal(event.status, 200);
  assert.equal(event.body.events[0].emote, 'wave');
  assert.equal(event.body.events[0].player, A);
  assert.equal(Object.hasOwn(event.body.events[0], 'cape'), false);
  assert.equal(Object.hasOwn(event.body.events[0], 'rank'), false);
  const clear = f.request('/v1/cosmetic-activity', { uuids: [A], cursor: event.body.cursor });
  assert.equal((await f.request('/v1/profile', undefined, alice.body.token, 'DELETE')).status, 200);
  assert.equal((await clear).body.events[0].emote, null);
  for (const body of [{ uuids: [], cursor: null }, { uuids: [A], cursor: 'bad' }, { uuids: ['invalid'], cursor: null }]) {
    assert.equal((await f.request('/v1/cosmetic-activity', body)).status, 400);
  }
});

test('actual HTTP service blocks future profiles and sprays, then unlocks without restarting',async t=>{
 let clock=NEW_YEAR_RELEASE-1;const f=await fixture(t,{now:()=>clock,adminKey:ADMIN_KEY}),alice=await f.login(),bob=await f.login(B,'AdinBob');
 const put=p=>f.request('/v1/profile',{...selection,...p},alice.body.token,'PUT');
 const variants=[{cape:'collection/titans_newyear_midnight'},{shield:'titans_newyear_prism'},{wings:'festive_newyear_starlight'},{wardrobe:{hat:'festive_newyear_midnight'}},{wardrobe:{companion:'festive_newyear_prism_pet'}}];
 for(const p of variants)assert.equal((await put(p)).status,403);
 assert.equal((await put({cape:'collection/titans_winter_snowglobe'})).status,200);
 const catalog=await f.request('/v1/catalog',undefined,undefined,'GET');assert.equal(catalog.body.seasonal.unlocked.length,3);
 const request={scope:'a'.repeat(64),dimension:'minecraft:overworld',x:0,y:64,z:0,visible:[B],place:{nonce:'44444444-4444-4444-8444-444444444444',design:'festive_newyear_midnight',bx:0,by:64,bz:1,face:2,cx:.5,cy:.5,cz:0,size:.75,rotation:0}};
 assert.equal((await f.request('/v1/sprays',request,alice.body.token)).status,403);
 clock=NEW_YEAR_RELEASE;
 for(const p of variants)assert.equal((await put(p)).status,200);
 const read=await f.request('/v1/profiles',{uuids:[A]},bob.body.token);assert.equal(read.body.seasonal.unlocked.length,6);assert.equal(read.body.profiles[A].wardrobe.companion,'festive_newyear_prism_pet');
 assert.equal((await f.request('/v1/sprays',request,alice.body.token)).status,200);
 const shared=await f.request('/v1/sprays',{...request,place:undefined,visible:[A]},bob.body.token);assert.equal(shared.body.sprays[0].design,'festive_newyear_midnight');
 clock=NEW_YEAR_RELEASE-1;const hidden=(await f.request('/v1/profiles',{uuids:[A]},bob.body.token)).body.profiles[A];assert.equal(hidden.wardrobe.companion,null);
 clock=NEW_YEAR_RELEASE;assert.equal((await f.request('/v1/profiles',{uuids:[A]},bob.body.token)).body.profiles[A].wardrobe.companion,'festive_newyear_prism_pet');
});

test('all ten Atelier collections and all ten emotes roundtrip between verified Minecraft users',async t=>{
  const f=await fixture(t),alice=await f.login(),bob=await f.login(B,'AdinBob');
  const themes=JSON.parse(await readFile(process.env.BADLION_TEST_FIXTURES?join(process.env.BADLION_TEST_FIXTURES,'atelier.json'):new URL('../../../main/resources/assets/adin/cosmetics/atelier.json',import.meta.url),'utf8'));
  const clips=['heart_hands','dab','air_guitar','robot','tai_chi','victory','shrug','shiver','conductor','star_pose'];
  assert.equal(themes.length,10);
  for(const [i,theme] of themes.entries()){
    const id=theme.id,look={cape:'collection/titans_'+id,shield:'titans_'+id,shieldSize:100,wings:'atelier_'+id,wardrobe:{hat:'atelier_'+id,companion:'atelier_'+id+'_pet',sword:'atelier_'+id+'_sword',bow:'atelier_'+id+'_bow',emote:clips[i],emoteNonce:i+1,emoteAge:0}};
    assert.equal((await f.request('/v1/profile',look,alice.body.token,'PUT')).status,200,id);
    const read=(await f.request('/v1/profiles',{uuids:[A]},bob.body.token)).body.profiles[A];
    for(const field of ['hat','companion','sword','bow','emote'])assert.equal(read.wardrobe[field],look.wardrobe[field]);
    assert.equal(read.cape,look.cape);assert.equal(read.shield,look.shield);assert.equal(read.wings,look.wings);
    // Added choices retain the existing text enum fields in cloud configurations.
    const schema=JSON.parse(await readFile(new URL('../config-schema.json',import.meta.url),'utf8'));
    assert(schema.customItems.settings.includes('sword')&&schema.customItems.settings.includes('bow'));
    assert.equal(schema.customItems.types.sword,'EnumSetting');assert.equal(schema.customItems.types.bow,'EnumSetting');
    const config={format:1,version:2,minecraft:'26.2',parts:['COSMETICS'],modules:{customItems:{enabled:true,settings:{sword:theme.label+' Blade',bow:theme.label+' Bow'}}}};
    assert.deepEqual(cleanConfig(config,schema).modules.customItems.settings,config.modules.customItems.settings);
  }
});

test('inline hologram formats are shared by regular verified accounts',async t=>{
  const f=await fixture(t,{adminKey:ADMIN_KEY}),alice=await f.login(),bob=await f.login(B,'AdinBob');
  const corpus=JSON.parse(await readFile(process.env.BADLION_TEST_FIXTURES?join(process.env.BADLION_TEST_FIXTURES,'hologram-markup.json'):new URL('../../../gametest/resources/hologram-markup.json',import.meta.url),'utf8'));
  const put=raw=>f.request('/v1/profile',{...selection,hologram:raw},alice.body.token,'PUT');
  for(const c of corpus.valid){
    assert.equal((await put(c.raw)).status,200,c.raw);
    assert.equal((await f.request('/v1/profiles',{uuids:[A]},bob.body.token)).body.profiles[A].hologram,cleanHologram(c.raw));
  }
  for(const bad of corpus.invalid)assert.equal((await put(bad)).status,422,bad);
});

test('premium HTTP protects private actions while verified accounts can publish any released cosmetic',async t=>{
  const f=await fixture(t,{adminKey:ADMIN_KEY});const alice=await f.login(),bob=await f.login(B,'AdinBob');
  assert.equal((await f.request('/v1/premium',{action:'dashboard'})).status,401);
  assert.equal((await f.request('/v1/admin/premium',{action:'grant',uuid:A,item:'royal'},alice.body.token)).status,401);
  const state={hologramEffect:'gradient',primary:0xFFD369,secondary:0x76D7FF,secondPet:'fox',petName:'Ember',petStage:999,entitled:true};
  assert.equal((await f.request('/v1/profile',{...selection,premium:state,hologram:'&6Team'},alice.body.token,'PUT')).status,200);
  let profile=(await f.request('/v1/profiles',{uuids:[A]})).body.profiles[A];assert.equal(profile.premium.petStage,1);assert.equal(profile.premiumEligible,true);assert.equal(profile.premiumValidForMillis,30000);assert.equal(profile.premium.secondPet,'fox');
  assert.equal((await f.request('/v1/profile',{cape:'collection/titans_royal',wings:'titans_royal',premium:state},alice.body.token,'PUT')).status,200);
  assert.equal((await f.request('/v1/premium',{action:'shareOutfit',name:'Royal',value:{cape:'collection/titans_royal',premium:state}},alice.body.token)).status,403);
  await f.request('/v1/admin/rank',{uuid:A,name:'AdinAlice',rank:'insider',actor:ACTOR},ADMIN_KEY,'PUT');
  const shared=await f.request('/v1/premium',{action:'shareOutfit',name:'Royal',value:{cape:'collection/titans_royal',premium:state}},alice.body.token);assert.equal(shared.status,200);
  const read=await f.request('/v1/premium',{action:'readShare',code:shared.body.code},bob.body.token);assert.equal(read.status,200);assert.equal(read.body.value.premium.petStage,undefined);
  assert.equal((await f.request('/v1/premium',{action:'backupSave',label:'unsafe',value:{config:{token:'secret'},outfits:[]}},alice.body.token)).status,422);
  await f.request('/v1/admin/rank',{uuid:A,name:'AdinAlice',rank:'user',actor:ACTOR},ADMIN_KEY,'PUT');
  profile=(await f.request('/v1/profiles',{uuids:[A]})).body.profiles[A];assert.equal(profile.rank,'user');assert.equal(profile.premium.secondPet,'fox');assert.equal(profile.premiumEligible,true);assert.equal(profile.cape,'collection/titans_royal');
});
test('holograms normalize colors and persist across rank expiry until explicitly cleared',async t=>{
  let time=10000;const f=await fixture(t,{adminKey:ADMIN_KEY,now:()=>time}),alice=await f.login();
  const put=value=>f.request('/v1/profile',{...selection,hologram:value},alice.body.token,'PUT');
  const read=async()=>(await f.request('/v1/profiles',{uuids:[A]})).body.profiles[A];
  await f.request('/v1/admin/rank',{uuid:A,name:'AdinAlice',rank:'insider',durationSeconds:60,actor:ACTOR},ADMIN_KEY,'PUT');
  assert.equal((await put('§6Hello &f♥')).status,200);assert.equal((await read()).hologram,'&6Hello &f♥');
  for(const bad of ['a'.repeat(33),'&kSecret','bad\nline','x\u202Ename','\uE100fake',123])assert.equal((await put(bad)).status,422);
  assert.equal((await put('&a'+'😀'.repeat(32))).status,200);
  await f.request('/v1/profile',selection,alice.body.token,'PUT');assert.equal((await read()).hologram,'&a'+'😀'.repeat(32));
  time+=61000;assert.equal((await read()).rank,'user');assert.equal((await read()).hologram,'&a'+'😀'.repeat(32));
  assert.equal((await put(null)).status,200);assert.equal((await read()).hologram,null);
});
test('community HTTP routes authenticate accounts and reserve report/verification actions for administrators',async t=>{
  const f=await fixture(t,{adminKey:ADMIN_KEY}),alice=await f.login();
  const listing=await f.request('/v1/configs/list',{view:'public'}),code=listing.body.entries[0].code;
  assert.equal((await f.request('/v1/community',{action:'reviews',code})).status,401);
  assert.equal((await f.request('/v1/community',{action:'review',code,rating:4,comment:'Useful'},alice.body.token)).status,200);
  const reviews=await f.request('/v1/community',{action:'reviews',code},alice.body.token);assert.equal(reviews.body.total,1);assert.equal(reviews.body.authorVerified,true);
  assert.equal((await f.request('/v1/admin/community',{action:'reports'},alice.body.token)).status,401);
  assert.equal((await f.request('/v1/admin/community',{action:'reports'},ADMIN_KEY)).status,200);
  assert.equal((await f.request('/v1/admin/community',{action:'verify',uuid:A,verified:true,actor:ACTOR},ADMIN_KEY)).status,200);
  const created=await f.request('/v1/community',{action:'createParty',name:'Friends'},alice.body.token);assert.equal(created.status,200);assert.equal(created.body.party.members[A],'AdinAlice');
});
async function fixture(t, options = {}) {
  const verifySession = async name => name === 'AdinAlice' ? { id: A, name } : name === 'AdinBob' ? { id: B, name } : null;
  const service = await createService({ file: null, friendFile: null, verifySession, ...options });
  service.server.listen(0, '127.0.0.1'); await once(service.server, 'listening');
  t.after(async () => { await new Promise(resolve => { service.server.close(resolve); service.server.closeIdleConnections(); }); await service.flush(); });
  const endpoint = `http://127.0.0.1:${service.server.address().port}`;
  async function request(path, body, token, method = 'POST', headers = {}) {
    const response = await fetch(endpoint + path, { method, headers: { ...(body !== undefined ? { 'Content-Type': 'application/json' } : {}), ...(token ? { Authorization: `Bearer ${token}` } : {}), ...headers }, body: body === undefined ? undefined : JSON.stringify(body) });
    return { status: response.status, body: await response.json() };
  }
  async function login(id = A, name = 'AdinAlice') {
    const challenge = await request('/v1/auth/challenge', { uuid: id, name }); assert.equal(challenge.status, 200);
    assert.equal(challenge.body.serverId, createHash('sha1').update(`adin-cosmetics:v1:${challenge.body.challengeId}`).digest('hex'));
    return request('/v1/auth/verify', { challengeId: challenge.body.challengeId });
  }
  return { ...service, request, login, endpoint };
}

test('account state is bound to the verified session without publishing or leaking another identity', async t => {
  const f = await fixture(t, { adminKey: ADMIN_KEY });
  const alice = await f.login(), bob = await f.login(B, 'AdinBob');
  const get = token => f.request('/v1/account', undefined, token, 'GET');
  assert.equal((await get()).status, 401);
  assert.equal((await get(ADMIN_KEY)).status, 401);
  const first = await get(alice.body.token);
  assert.equal(first.status, 200);
  assert.equal(first.body.uuid, A); assert.equal(first.body.name, 'AdinAlice');
  assert.equal(first.body.rank, 'user'); assert.equal(first.body.rankExpiresAt, null);
  assert.deepEqual(first.body.premium, { eligible: false, passUntil: 0, expiresAt: 0 });
  assert.equal(first.body.validForSeconds, 30);
  await f.request('/v1/admin/rank', { uuid: A, name: 'AdinAlice', rank: 'admin', actor: ACTOR }, ADMIN_KEY, 'PUT');
  assert.equal((await get(alice.body.token)).body.rank, 'admin');
  assert.equal((await get(alice.body.token)).body.premium.eligible, true);
  assert.equal((await get(alice.body.token)).body.premium.expiresAt, null);
  assert.equal((await get(bob.body.token)).body.rank, 'user');
  assert.equal((await f.request('/v1/account?uuid=' + A, undefined, bob.body.token, 'GET')).status, 404);
  assert.deepEqual((await f.request('/v1/profiles', { uuids: [A, B] })).body.profiles, {});
  assert.equal(JSON.stringify(first.body).includes(alice.body.token), false);
});

test('account state immediately reflects rank expiry and separately granted premium time', async t => {
  let clock = Date.now();
  const f = await fixture(t, { adminKey: ADMIN_KEY, now: () => clock });
  const alice = await f.login();
  const get = () => f.request('/v1/account', undefined, alice.body.token, 'GET');
  await f.request('/v1/admin/rank', { uuid: A, name: 'AdinAlice', rank: 'insider', durationSeconds: 60, actor: ACTOR }, ADMIN_KEY, 'PUT');
  const granted = (await get()).body;
  assert.equal(granted.rankExpiresAt, clock + 60_000); assert.equal(granted.premium.eligible, true);
  assert.equal(granted.premium.expiresAt, clock + 60_000);
  clock += 60_001;
  const expired = (await get()).body;
  assert.equal(expired.rank, 'user'); assert.equal(expired.premium.eligible, false);
  await f.request('/v1/admin/premium', { action: 'grant', uuid: A, item: 'premium_30d' }, ADMIN_KEY);
  const pass = (await get()).body;
  assert.equal(pass.rank, 'user'); assert.equal(pass.premium.eligible, true);
  assert.equal(pass.premium.passUntil, clock + 30 * 86_400_000);
  assert.equal(pass.premium.expiresAt, pass.premium.passUntil);
  clock = pass.premium.passUntil;
  const newLogin = await f.login();
  assert.equal((await f.request('/v1/account', undefined, newLogin.body.token, 'GET')).body.premium.eligible, false);
});

test('public health/catalog and two independent Minecraft identities exchange selections', async t => {
  const f = await fixture(t);
  assert.equal((await f.request('/health', undefined, undefined, 'GET')).status, 200);
  const catalog = await f.request('/v1/catalog', undefined, undefined, 'GET');
  const bundled = JSON.parse(await readFile(new URL('../catalog.json', import.meta.url), 'utf8'));
  assert.deepEqual(catalog.body.capes, bundled.capes);
  assert.equal(catalog.body.shields.length, 76);
  const alice = await f.login(), bob = await f.login(B, 'AdinBob');
  assert.equal(alice.status, 200); assert.equal(bob.status, 200);
  assert.equal((await f.request('/v1/profile', selection, alice.body.token, 'PUT')).status, 200);
  const bobSelection = { cape: 'adin_animated', shield: 'solar_lion', shieldSize: 100 };
  assert.equal((await f.request('/v1/profile', bobSelection, bob.body.token, 'PUT')).status, 200);
  const read = await f.request('/v1/profiles', { uuids: [A, B] });
  assert.deepEqual(read.body.profiles[A], publicSelection(selection)); assert.deepEqual(read.body.profiles[B], publicSelection(bobSelection));
  assert.equal((await f.request('/v1/profile', undefined, alice.body.token, 'DELETE')).status, 200);
  const deleted = await f.request('/v1/profiles', { uuids: [A, B] });
  assert.equal(deleted.body.profiles[A], undefined); assert.deepEqual(deleted.body.profiles[B], publicSelection(bobSelection));
});
test('unauthenticated, forged, mismatched and replayed authentication are rejected', async t => {
  const f = await fixture(t);
  assert.equal((await f.request('/v1/profile', selection, undefined, 'PUT')).status, 401);
  assert.equal((await f.request('/v1/profile', selection, 'x'.repeat(43), 'PUT')).status, 401);
  assert.equal((await f.login(B, 'AdinAlice')).status, 401);
  assert.equal((await f.login(A, 'NoAccount')).status, 401);
  const challenge = await f.request('/v1/auth/challenge', { uuid: A, name: 'AdinAlice' });
  const proof = { challengeId: challenge.body.challengeId };
  const results = await Promise.all([f.request('/v1/auth/verify', proof), f.request('/v1/auth/verify', proof)]);
  assert.deepEqual(results.map(r => r.status).sort(), [200, 401]);
});
test('authentication cannot write or delete another UUID supplied in a request body', async t => {
  const f = await fixture(t), login = await f.login();
  assert.equal((await f.request('/v1/profile', { ...selection, uuid: B }, login.body.token, 'PUT')).status, 200);
  const read = await f.request('/v1/profiles', { uuids: [A, B] });
  assert.deepEqual(read.body.profiles[A], publicSelection(selection)); assert.equal(read.body.profiles[B], undefined);
});
test('strict allowlist, ranges, JSON, UUIDs and batch bounds', async t => {
  const f = await fixture(t), login = await f.login();
  for (const bad of [{ ...selection, cape: 'file/C:/private.png' }, { ...selection, shield: 'https://example.org/image' }, { ...selection, shieldSize: 151 }, { ...selection, shieldSize: '100' }, { ...selection, shieldSize: 100.5 }]) assert.equal((await f.request('/v1/profile', bad, login.body.token, 'PUT')).status, 422);
  assert.equal((await f.request('/v1/profiles', { uuids: Array(129).fill(A) })).status, 400);
  assert.equal((await f.request('/v1/profiles', { uuids: ['invalid'] })).status, 400);
  assert.equal((await f.request('/v1/auth/challenge', { uuid: A, name: 'invalid name' })).status, 400);
  assert.equal((await fetch(f.endpoint + '/v1/profiles', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: '{bad' })).status, 400);
  assert.equal((await f.request('/v1/profiles', { uuids: [A], extra: 'x'.repeat(17_000) })).status, 413);
});
test('challenge expiry, upstream identity failures and session expiry', async t => {
  let time = Date.now(); const f = await fixture(t, { now: () => time });
  const challenge = await f.request('/v1/auth/challenge', { uuid: A, name: 'AdinAlice' });
  time += 60_001; assert.equal((await f.request('/v1/auth/verify', { challengeId: challenge.body.challengeId })).status, 401);
  const login = await f.login(); time += 6 * 60 * 60 * 1000 + 1;
  assert.equal((await f.request('/v1/profile', selection, login.body.token, 'PUT')).status, 401);
  const unavailable = await fixture(t, { verifySession: async () => { throw new Error('secret must not be returned'); } });
  const bad = await unavailable.login(); assert.equal(bad.status, 503); assert.equal(JSON.stringify(bad.body).includes('secret'), false);
});
test('inactive mod profiles disappear after two minutes', async t => {
  let time = Date.now(); const f = await fixture(t, { now: () => time }), login = await f.login();
  await f.request('/v1/profile', selection, login.body.token, 'PUT');
  time += 120_001; assert.deepEqual((await f.request('/v1/profiles', { uuids: [A] })).body.profiles, {});
  await f.request('/v1/profile', selection, login.body.token, 'PUT');
  assert.deepEqual((await f.request('/v1/profiles', { uuids: [A] })).body.profiles[A], publicSelection(selection));
});
test('atomic persistence, concurrent updates, restart and no tokens in storage', async t => {
  const directory = await mkdtemp(join(tmpdir(), 'adin-cosmetics-test-'));
  const file = join(directory, 'profiles.json'), f = await fixture(t, { file }), login = await f.login();
  const writes = Array.from({ length: 8 }, (_, i) => f.request('/v1/profile', { ...selection, shieldSize: 100 + i }, login.body.token, 'PUT'));
  assert.equal((await Promise.all(writes)).every(r => r.status === 200), true); await f.flush();
  const raw = await readFile(file, 'utf8'); assert.equal(raw.includes(login.body.token), false);
  const reopened = await fixture(t, { file });
  const recovered = (await reopened.request('/v1/profiles', { uuids: [A] })).body.profiles[A];
  assert.deepEqual(recovered, publicSelection(JSON.parse(raw).profiles.map(({ cape, shield, shieldSize }) => ({ cape, shield, shieldSize }))[0]));
  assert.equal((await reopened.request('/v1/profile', selection, login.body.token, 'PUT')).status, 401);
});
test('corrupt storage is not silently overwritten and failed saves roll back', async t => {
  const directory = await mkdtemp(join(tmpdir(), 'adin-cosmetics-test-')), file = join(directory, 'bad.json');
  await writeFile(file, 'not json'); await assert.rejects(createService({ file }));
  assert.equal(await readFile(file, 'utf8'), 'not json');
  const blocked = join(directory, 'blocked', 'profiles.json');
  const f = await fixture(t, { file: blocked }), login = await f.login();
  // Other durable stores may already have created the parent during startup.
  await mkdir(`${blocked}.tmp`, { recursive: true });
  assert.equal((await f.request('/v1/profile', selection, login.body.token, 'PUT')).status, 503);
  assert.deepEqual((await f.request('/v1/profiles', { uuids: [A] })).body.profiles, {});
});
test('rate limit cannot be bypassed with a forged proxy header by default', async t => {
  const f = await fixture(t, { rateLimit: 2 });
  assert.equal((await f.request('/health', undefined, undefined, 'GET')).status, 200);
  assert.equal((await f.request('/health', undefined, undefined, 'GET')).status, 200);
  assert.equal((await f.request('/health', undefined, undefined, 'GET', { 'X-Forwarded-For': '192.0.2.1' })).status, 429);
});

test('ranks require the separate administrator key and cannot be forged by cosmetic clients', async t => {
  const f = await fixture(t, { adminKey: ADMIN_KEY }), login = await f.login();
  const grant = { uuid: A, name: 'AdinAlice', rank: 'admin', durationSeconds: null, actor: ACTOR };
  for (const token of [undefined, 'incorrect', login.body.token]) assert.equal((await f.request('/v1/admin/rank', grant, token, 'PUT')).status, 401);
  await f.request('/v1/profile', { ...selection, rank: 'admin', rankExpiresAt: null }, login.body.token, 'PUT');
  assert.equal((await f.request('/v1/profiles', { uuids: [A] })).body.profiles[A].rank, 'user');
  assert.equal((await f.request('/v1/admin/rank', grant, ADMIN_KEY, 'PUT')).status, 200);
  await f.request('/v1/profile', { ...selection, rank: 'user' }, login.body.token, 'PUT');
  assert.equal((await f.request('/v1/profiles', { uuids: [A] })).body.profiles[A].rank, 'admin');
});

test('temporary ranks expire to user, permanent ranks persist, and absent mod users have no badge', async t => {
  let time = Date.now(); const f = await fixture(t, { adminKey: ADMIN_KEY, now: () => time }), login = await f.login();
  const assign = rank => f.request('/v1/admin/rank', { uuid: A, name: 'AdinAlice', rank, durationSeconds: rank === 'insider' ? 60 : null, actor: ACTOR }, ADMIN_KEY, 'PUT');
  await assign('insider');
  assert.deepEqual((await f.request('/v1/profiles', { uuids: [A] })).body.profiles, {});
  await f.request('/v1/profile', selection, login.body.token, 'PUT');
  let value = (await f.request('/v1/profiles', { uuids: [A] })).body.profiles[A];
  assert.equal(value.rank, 'insider'); assert.equal(value.rankExpiresAt, time + 60_000);
  time += 60_001; assert.equal((await f.request('/v1/profiles', { uuids: [A] })).body.profiles[A].rank, 'user');
  await assign('admin'); time += 30_000;
  assert.equal((await f.request('/v1/profiles', { uuids: [A] })).body.profiles[A].rank, 'admin');
  await assign('user'); assert.equal((await f.request('/v1/profiles', { uuids: [A] })).body.profiles[A].rank, 'user');
});

test('rank validation, separate atomic persistence and restart do not expose administrator keys', async t => {
  const directory = await mkdtemp(join(tmpdir(), 'titans-ranks-test-')), rankFile = join(directory, 'ranks.json');
  const f = await fixture(t, { adminKey: ADMIN_KEY, rankFile });
  const grant = { uuid: A, name: 'AdinAlice', rank: 'youtube', durationSeconds: null, actor: ACTOR };
  for (const bad of [{ ...grant, rank: 'future_rank' }, { ...grant, durationSeconds: -1 }, { ...grant, durationSeconds: 60.5 }, { ...grant, durationSeconds: 1e99 }, { ...grant, actor: 'fake' }, { ...grant, name: '../x' }, { ...grant, rank: 'user', durationSeconds: 60 }]) assert.ok((await f.request('/v1/admin/rank', bad, ADMIN_KEY, 'PUT')).status >= 400);
  assert.equal((await f.request('/v1/admin/rank', grant, ADMIN_KEY, 'PUT')).status, 200);
  const body = await readFile(rankFile, 'utf8'); assert.equal(body.includes(ADMIN_KEY), false);
  const restored = await createRanks({ file: rankFile }); assert.equal(restored.get(A).rank, 'youtube');
  await assert.rejects(createRanks({ file: rankFile, now: () => 0 }).then(async store => { await store.assign({ ...grant, uuid: 'not a uuid' }); }));
  const corrupt = join(directory, 'corrupt.json'); await writeFile(corrupt, 'invalid'); await assert.rejects(createRanks({ file: corrupt })); assert.equal(await readFile(corrupt, 'utf8'), 'invalid');
});

test('failed rank persistence preserves the previous grant and queued concurrent grants survive restart', async t => {
  const directory = await mkdtemp(join(tmpdir(), 'titans-rank-write-test-')), rankFile = join(directory, 'ranks.json');
  const store = await createRanks({ file: rankFile });
  const grant = { uuid: A, name: 'AdinAlice', rank: 'insider', actor: ACTOR };
  await store.assign(grant);
  // An unrelated directory at the temporary-file path makes this save fail, even when run as root.
  await mkdir(rankFile + '.tmp');
  await assert.rejects(store.assign({ ...grant, rank: 'admin' }));
  assert.equal(store.get(A).rank, 'insider');
  assert.equal((await createRanks({ file: rankFile })).get(A).rank, 'insider');
  const concurrentFile = join(directory, 'concurrent.json'), concurrent = await createRanks({ file: concurrentFile });
  await Promise.all([concurrent.assign({ ...grant, rank: 'mod' }), concurrent.assign({ ...grant, uuid: B, name: 'AdinBob', rank: 'youtube' })]);
  const restored = await createRanks({ file: concurrentFile });
  assert.equal(restored.get(A).rank, 'mod'); assert.equal(restored.get(B).rank, 'youtube');
});


test('wardrobe v4 shares hats, buddies, colors, material-specific items and bounded emote ages',async t=>{
 let time=100000;const f=await fixture(t,{now:()=>time}),alice=await f.login();
 const appearance={hat:'headwear_1',companion:'dragon',sword:'ice_sword',bow:'ice_bow',hatColor:0x35BBDD,wingsColor:0xAABBCC,itemColor:0xFFFFFF,leftShoulder:false,emote:'wave',emoteNonce:123456,emoteAge:100};
 const value={...selection,wings:'frostwing',wingsSize:100,wingsSpeed:100,wardrobe:appearance};
 assert.equal((await f.request('/v1/profile',value,alice.body.token,'PUT')).status,200);
 let read=await f.request('/v1/profiles',{uuids:[A]});assert.deepEqual(read.body.profiles[A].wardrobe,appearance);
 const sizes={'hat:headwear_1':125,'hat:headwear_2':80};
 assert.equal((await f.request('/v1/profile',{...value,sizes},alice.body.token,'PUT')).status,200);
 assert.deepEqual((await f.request('/v1/profiles',{uuids:[A]})).body.profiles[A].sizes,sizes);
 const hatPositions = {headwear_1:{x:2,y:4,z:-1},headwear_2:{x:0,y:-3,z:0}};
 assert.equal((await f.request('/v1/profile',{...value,sizes,hatPositions},alice.body.token,'PUT')).status,200);
 assert.deepEqual((await f.request('/v1/profiles',{uuids:[A]})).body.profiles[A].hatPositions,hatPositions);
 for(const invalid of [{headwear_1:{x:17}},{headwear_1:{y:1.5}},{unknown:{x:0}},[]]) {
   assert.equal((await f.request('/v1/profile',{...value,hatPositions:invalid},alice.body.token,'PUT')).status,422);
 }
 assert.equal((await f.request('/v1/profile',{...value,sizes:{'hat:headwear_1':151}},alice.body.token,'PUT')).status,422);
 time+=1200;read=await f.request('/v1/profiles',{uuids:[A]});assert.equal(read.body.profiles[A].wardrobe.emoteAge,1300);
 time+=6000;read=await f.request('/v1/profiles',{uuids:[A]});assert.equal(read.body.profiles[A].wardrobe.emoteAge,6000);
 for(const invalid of [{hat:'file:///secret'},{companion:'unknown'},{sword:'ice_bow'},{hatColor:-1},{wingsColor:16777216},{itemColor:1.1},{leftShoulder:'true'},{emote:'inject'},{emoteAge:6001},{emoteNonce:9007199254740992}])assert.equal((await f.request('/v1/profile',{...value,wardrobe:{...appearance,...invalid}},alice.body.token,'PUT')).status,422);
 const health=await f.request('/health',undefined,undefined,'GET');assert.equal(health.body.version,20);assert(health.body.capabilities.includes('cosmeticActivity'));assert(health.body.capabilities.includes('launcherChat'));assert(health.body.capabilities.includes('wardrobe'));assert(health.body.capabilities.includes('community'));assert(health.body.capabilities.includes('inlineHolograms'));assert(health.body.capabilities.includes('accountState'));assert(health.body.capabilities.includes('freeCosmetics'));assert(health.body.capabilities.includes('hatPositions'));
 // The old six-field client still reads the same profile and can publish a legacy profile afterwards.
 assert.equal((await f.request('/v1/profile',selection,alice.body.token,'PUT')).status,200);
 assert.deepEqual((await f.request('/v1/profiles',{uuids:[A]})).body.profiles[A],publicSelection(selection));
});
