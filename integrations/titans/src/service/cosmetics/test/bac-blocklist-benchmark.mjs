import assert from 'node:assert/strict';
import { mkdtemp, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { performance } from 'node:perf_hooks';
import { createBac } from '../bac.mjs';
import { uuid } from '../server.mjs';

const file = join(await mkdtemp(join(tmpdir(), 'bac-benchmark-')), 'cases.json');
const size = Number(process.argv[2] ?? 20_000);
assert.ok(Number.isInteger(size) && size > 0 && size <= 20_000);
const now = Date.now();
const cases = Array.from({ length: size }, (_, index) => {
  const id = `10000000-0000-4000-8000-${index.toString(16).padStart(12, '0')}`;
  return [id, { name: `Player${index}`, reason: 'Synthetic fixture', createdAt: now - (index * 239 % size),
    expiresAt: now + 86400000, moderator: '20000000-0000-4000-8000-000000000000' }];
});
await writeFile(file, JSON.stringify({ format: 1, cases }));
const bac = await createBac({ file, now: () => now, uuid, rank: () => ({ rank: 'user' }) });
const legacyPath = () => bac.publicList().map(entry => entry.uuid).join('\n');
const blocklistPath = () => bac.blocklist();
assert.deepEqual(legacyPath().split('\n').sort(), blocklistPath().split('\n').sort());
function elapsed(operations) {
  const start = performance.now();
  for (const operation of operations) operation();
  return performance.now() - start;
}
let legacyMs = 0;
let candidateMs = 0;
for (let run = 0; run < 10; run++) {
  legacyPath();
  blocklistPath();
}
const legacy = Array(25).fill(legacyPath);
const candidate = Array(25).fill(blocklistPath);
for (let run = 0; run < 4; run++) {
  if (run % 2 === 0) {
    legacyMs += elapsed(legacy);
    candidateMs += elapsed(candidate);
  } else {
    candidateMs += elapsed(candidate);
    legacyMs += elapsed(legacy);
  }
}
console.log(JSON.stringify({ node: process.version, caseCount: size, iterationsPerPath: 100,
  legacyMs, candidateMs, sameAccounts: true }));
