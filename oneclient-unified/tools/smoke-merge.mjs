import fs from 'node:fs';
import path from 'node:path';
import { ROOT, readJson, writeJson, walk } from './common.mjs';
import { mergeJars } from './merge.mjs';
import { validateJar } from './validate-jar.mjs';

const minecraft = process.argv[2] || '26.3';
const reports = walk(path.join(ROOT, 'build')).filter(f => /source-builds[^/\\]*\.json$/.test(f));
const available = new Map();
for (const report of reports) for (const item of readJson(report)) {
  if (item.status === 'built' && item.artifacts[minecraft]) available.set(item.name, item.artifacts[minecraft]);
}
// A diagnostic partial artifact, deliberately outside dist and never advertised as a complete build.
const runtime = readJson(path.join(ROOT, 'build/runtime/classpath.json'));
const inputs = [...available.entries()].flatMap(([name, files]) => files.map(f => ({ source: `${name}/${path.basename(f)}`, bytes: fs.readFileSync(f) })));
console.log(`Smoke merging ${available.size} source projects: ${[...available.keys()].join(', ')}`);
try {
  const result = mergeJars(inputs, { minecraft, loader: minecraft === '1.8.9' ? 'ornithe' : 'fabric', runtimeBytes: fs.readFileSync(runtime.jar) });
  const validation = validateJar(result.bytes);
  const dest = path.join(ROOT, 'build', 'smoke', `partial-${minecraft}.jar`);
  fs.mkdirSync(path.dirname(dest), { recursive: true }); fs.writeFileSync(dest, result.bytes);
  writeJson(dest + '.report.json', { ...result.report, validation, partial: true });
  console.log(JSON.stringify(validation, null, 2));
} catch (e) {
  writeJson(path.join(ROOT, 'build', `smoke-failure-${minecraft}.json`), { message: e.message, conflicts: e.conflicts });
  console.error(e.message); process.exitCode = 1;
}
