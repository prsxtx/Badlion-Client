import test from 'node:test';
import assert from 'node:assert/strict';
import { mkdtemp, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { createClientSystems, CAPABILITIES } from '../client-systems.mjs';

const user = '00000000-0000-0000-0000-000000000001';
const admin = '00000000-0000-0000-0000-000000000002';
const owner = '00000000-0000-0000-0000-000000000003';
const rank = id => ({ rank: id === admin ? 'admin' : id === owner ? 'owner' : 'user' });

test('catalog history is durable, deduplicated and detached from caller objects', async t => {
  const directory = await mkdtemp(join(tmpdir(), 'badlion-catalog-audit-'));
  t.after(() => rm(directory, { recursive: true, force: true }));
  const file = join(directory, 'state.json');
  let api = await createClientSystems({ file, rank });
  const counts = { capes: 22, wings: 3 };
  await api.recordCatalog('a'.repeat(64), counts);
  counts.capes = 999;
  assert.equal(api.inspect().audit[0].details.counts.capes, 22);
  await api.recordCatalog('a'.repeat(64), counts);
  api = await createClientSystems({ file, rank });
  await api.recordCatalog('a'.repeat(64), counts);
  assert.equal(api.inspect().audit.length, 1);
  await api.recordCatalog('b'.repeat(64), counts);
  assert.equal(api.inspect().audit.length, 2);
  assert.equal(api.inspect().audit[1].details.previous, 'a'.repeat(64));
  assert.equal(api.inspect().revision, 0, 'observation does not race the control revision');
});

test('default rights, per-module revocation, owner rights and stale updates', async () => {
  const api = await createClientSystems({ rank });
  assert.ok(Object.values(api.policy(admin).permissions).every(Boolean));
  assert.ok(Object.values(api.policy(user).permissions).every(value => !value));
  await api.configure({ action: 'permissions', uuid: admin, permissions: { esp: false }, expectedRevision: 0 });
  assert.equal(api.policy(admin).permissions.esp, false);
  assert.equal(api.policy(admin).permissions.chams, true);
  await assert.rejects(api.configure({ action: 'feature', feature: 'sprays', enabled: false, percent: 0, expectedRevision: 0 }), { status: 409 });
  await api.configure({ action: 'permissions', uuid: owner, permissions: Object.fromEntries(CAPABILITIES.map(key => [key, false])), expectedRevision: 1 });
  assert.ok(Object.values(api.policy(owner).permissions).every(Boolean));
  assert.equal(api.inspect().audit.length, 2);
});

test('rollouts are deterministic, can be disabled completely and survive restart', async t => {
  const directory = await mkdtemp(join(tmpdir(), 'badlion-client-systems-'));
  t.after(() => rm(directory, { recursive: true, force: true }));
  const file = join(directory, 'state.json');
  let api = await createClientSystems({ file, rank });
  await api.configure({ action: 'feature', feature: 'clothCapes', enabled: true, percent: 50, expectedRevision: 0 });
  const choice = api.policy(user).features.clothCapes;
  api = await createClientSystems({ file, rank });
  assert.equal(api.policy(user).features.clothCapes, choice);
  await api.configure({ action: 'feature', feature: 'clothCapes', enabled: false, percent: 100, expectedRevision: 1 });
  assert.equal(api.policy(user).features.clothCapes, false);
  await assert.rejects(api.configure({ action: 'feature', feature: '__proto__', enabled: true, percent: 100, expectedRevision: 2 }), { status: 422 });
  assert.equal(api.inspect().revision, 2);
});

test('concurrent changes serialize; only one matching revision wins', async () => {
  const api = await createClientSystems({ rank });
  const update = { action: 'feature', feature: 'sprays', enabled: true, percent: 1, expectedRevision: 0 };
  const results = await Promise.allSettled([api.configure(update), api.configure(update)]);
  assert.equal(results.filter(result => result.status === 'fulfilled').length, 1);
  assert.equal(api.inspect().revision, 1);
});

test('issue privacy, secret redaction, reproduction data and release linkage', async () => {
  const api = await createClientSystems({ rank, now: () => 1234 });
  await assert.rejects(api.submitIssue(user, {}), { status: 422 });
  const receipt = await api.submitIssue(user, { title: 'Cape does not equip', steps: 'Press equip. Bearer abcsecret password=secret', clientVersion: '0.1.55', minecraft: '26.2' });
  assert.equal(api.issues(admin).length, 0);
  assert.equal(api.issues(user).length, 1);
  assert.ok(!JSON.stringify(api.issues(user)).includes('abcsecret'));
  assert.ok(!JSON.stringify(api.issues(user)).includes('password=secret'));
  await api.updateIssue({ id: receipt.id, status: 'fixed', fixedIn: '0.1.56' });
  assert.equal(api.issues(user)[0].fixedIn, '0.1.56');
  assert.equal(api.inspect().audit[0].details.status, 'fixed');
  for (let i = 1; i < 10; i++) await api.submitIssue(user, { title: 'Issue', steps: 'Steps', clientVersion: '0.1.55', minecraft: '26.2' });
  await assert.rejects(api.submitIssue(user, { title: 'Issue', steps: 'Steps', clientVersion: '0.1.55', minecraft: '26.2' }), { status: 429 });
});
