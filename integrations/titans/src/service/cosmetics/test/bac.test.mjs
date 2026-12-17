import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { mkdtemp, readFile, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import test from 'node:test';
import { createBac } from '../bac.mjs';
import { uuid } from '../server.mjs';

test('migrates an existing case with a stable ID and persists later decisions', async () => {
  const folder = await mkdtemp(join(tmpdir(), 'bac-storage-test-'));
  const file = join(folder, 'bac-cases.json');
  const account = randomUUID();
  const moderator = randomUUID();
  const actor = '123456789012345678';
  const key = 'synthetic-bac-key-used-only-by-this-test';
  const authorization = `Bearer ${key}`;
  const opts = { file, now: () => 10_000, rank: () => ({ rank: 'owner' }), uuid, key, staff: { [actor]: moderator } };
  await writeFile(file, JSON.stringify({ format: 1, cases: [[account, {
    name: 'TestPlayer', reason: 'Prior decision', moderator, createdAt: 1_000, expiresAt: 100_000, notice: 'disabled',
  }]] }));
  const first = await createBac(opts);
  const initialId = first.review(authorization, { actor, action: 'info', uuid: account }).caseId;
  const loaded = await createBac(opts);
  assert.equal(loaded.review(authorization, { actor, action: 'info', uuid: account }).caseId, initialId);
  const unban = await loaded.moderate(authorization, { actor, action: 'unban', uuid: account });
  assert.equal(unban.caseId, initialId);
  assert.equal(JSON.parse(await readFile(file, 'utf8')).format, 2);
  const restarted = await createBac(opts);
  assert.equal(restarted.blocklist(), '');
  assert.deepEqual(restarted.review(authorization, { actor, action: 'case', caseId: initialId }).events
    .map(event => event.action), ['ban', 'unban']);
});
