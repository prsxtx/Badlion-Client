import fs from 'node:fs';
import path from 'node:path';
import { unzipSync, strFromU8 } from 'fflate';
import { successfulBuilds } from './build-reports.mjs';
import { ROOT, sha256, writeJson } from './common.mjs';
const minecraft = process.argv[2], query = process.argv[3];
if (!minecraft || !query) throw Error('Supply Minecraft version and library filename/ID query');
const found = [], seen = new Set();
function visit(bytes, source) {
  const entries = unzipSync(bytes), hash = sha256(bytes);
  if (seen.has(hash)) return; seen.add(hash);
  const metadata = entries['fabric.mod.json'] ? JSON.parse(strFromU8(entries['fabric.mod.json'])) : null;
  if (source.includes(query) || metadata?.id.includes(query)) {
    const file = path.join(ROOT, 'build/inspection', minecraft, `${metadata?.id ?? 'plain'}-${hash.slice(0, 10)}.jar`);
    fs.mkdirSync(path.dirname(file), { recursive: true }); fs.writeFileSync(file, bytes);
    found.push({ source, file, metadata, sha256: hash, entries: Object.fromEntries(Object.entries(entries).filter(([n]) => !n.endsWith('/')).map(([n, b]) => [n, sha256(b)])) });
    console.log(JSON.stringify({ source, file, id: metadata?.id, version: metadata?.version, classes: Object.keys(entries).filter(n => n.endsWith('.class')).length }));
  }
  for (const jar of metadata?.jars ?? []) visit(entries[jar.file], source + '!/' + jar.file);
}
for (const [name, { files }] of successfulBuilds(minecraft)) for (const file of files) visit(fs.readFileSync(file), name + '/' + path.basename(file));
writeJson(path.join(ROOT, 'build/inspection', minecraft, `${query.replaceAll('/', '_')}.json`), found);
if (found.length === 2) console.log(JSON.stringify({ differences: [...new Set(found.flatMap(f => Object.keys(f.entries)))].filter(n => found[0].entries[n] !== found[1].entries[n]) }));
