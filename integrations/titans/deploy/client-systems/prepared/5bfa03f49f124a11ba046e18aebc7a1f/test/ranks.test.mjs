import test from 'node:test';
import assert from 'node:assert/strict';
import {mkdtemp, readFile, rm} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {createRanks, RANKS} from '../ranks.mjs';

test('every configured rank can be granted, persisted, expired and reset', async () => {
  const expected = ['user', 'insider', 'mod', 'srmod', 'admin', 'twitch', 'youtube', 'beta', 'vip', 'insiderplus', 'owner'];
  assert.deepEqual(RANKS, expected);
  const directory = await mkdtemp(join(tmpdir(), 'badlion-ranks-'));
  const uuid = '12345678-1234-4234-8234-123456789abc';
  const actor = '123456789012345678';
  let now = 1_000_000;
  const file = join(directory, 'grants.json');
  try {
    const store = await createRanks({file, now: () => now});
    for (const rank of expected) {
      const result = await store.assign({uuid, name: 'RankProbe', rank, actor});
      assert.equal(result.rank, rank);
      assert.equal(result.rankExpiresAt, null);
      const restored = await createRanks({file, now: () => now});
      assert.equal(restored.get(uuid).rank, rank);
    }
    await store.assign({uuid, name: 'RankProbe', rank: 'insiderplus', actor, durationSeconds: 60});
    now += 60_001;
    assert.equal(store.get(uuid).rank, 'user');
    assert.throws(() => store.assign({uuid, name: 'RankProbe', rank: 'Insider+', actor}), /Unknown rank/);
    assert.throws(() => store.assign({uuid, name: 'RankProbe', rank: 'owner', actor, durationSeconds: 1}), /Duration/);
    const persisted = JSON.parse(await readFile(file, 'utf8'));
    assert.equal(persisted.grants[0].rank, 'insiderplus');
  } finally {
    await rm(directory, {recursive: true, force: true});
  }
});
