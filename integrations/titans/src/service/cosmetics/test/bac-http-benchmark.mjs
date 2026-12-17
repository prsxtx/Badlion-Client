import { once } from 'node:events';
import { mkdtemp, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { performance } from 'node:perf_hooks';
import { createService } from '../server.mjs';

const now = Date.now();
console.log('active_bans,requests,p50_ms,p95_ms,max_ms,response_bytes');
for (const size of [10, 50, 100, 250, 500, 1000]) {
  const folder = await mkdtemp(join(tmpdir(), 'bac-http-benchmark-'));
  const cases = Array.from({ length: size }, (_, i) => [
    `10000000-0000-4000-8000-${i.toString(16).padStart(12, '0')}`,
    { name: `Player${i}`, createdAt: now - i, expiresAt: now + 60_000 },
  ]);
  await writeFile(join(folder, 'bac-cases.json'), JSON.stringify({ format: 1, cases }));
  const { server } = await createService({ file: join(folder, 'profiles.json'), now: () => now });
  server.listen(0, '127.0.0.1');
  await once(server, 'listening');
  const url = `http://127.0.0.1:${server.address().port}/v1/bac/blocklist`;
  const times = [];
  let bytes = 0;
  try {
    for (let run = -20; run < 100; run++) {
      const start = performance.now();
      const response = await fetch(url);
      if (!response.ok) throw Error(`Received HTTP ${response.status}`);
      bytes = (await response.arrayBuffer()).byteLength;
      if (run >= 0) times.push(performance.now() - start);
    }
  } finally {
    await new Promise(resolve => server.close(resolve));
  }
  times.sort((a, b) => a - b);
  console.log([size, times.length, times[50].toFixed(3), times[95].toFixed(3), times.at(-1).toFixed(3), bytes].join(','));
}
