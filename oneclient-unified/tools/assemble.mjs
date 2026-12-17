import fs from 'node:fs';
import path from 'node:path';
import { ROOT, readJson, writeJson, sha256 } from './common.mjs';
import { successfulBuilds } from './build-reports.mjs';
import { mergeJars } from './merge.mjs';
import { validateJar } from './validate-jar.mjs';

const version = process.argv.find(a => a.startsWith('--version='))?.slice(10);
const buildVersion = process.argv.find(a => a.startsWith('--build-version='))?.slice(16) ?? '0.1.0';
if (!/^\d+\.\d+\.\d+(?:-[a-zA-Z0-9.-]+)?$/.test(buildVersion)) throw Error('Invalid client build version');
const targets = readJson(path.join(ROOT, 'config/versions.json')).filter(v => !version || v.minecraft === version);
if (!targets.length) throw Error('Unknown Minecraft version');
const runtime = readJson(path.join(ROOT, 'build/runtime/classpath.json'));
const upstreams = readJson(path.join(ROOT, 'config/upstreams.json'));
for (const target of targets) {
  const available = successfulBuilds(target.minecraft);
  const missing = target.modules.filter(name => !available.has(name));
  if (missing.length) {
    console.error(`${target.minecraft}: no complete release; missing successful source builds: ${missing.join(', ')}`);
    process.exitCode = 1; continue;
  }
  try {
    const sourceBuilds = target.modules.map(name => ({ name, ...available.get(name) }));
    const inputs = sourceBuilds.flatMap(({ name, files }) => files.map(file => ({ source: `${name}/${path.basename(file)}`, bytes: fs.readFileSync(file) })));
    const result = mergeJars(inputs, { ...target, buildVersion, runtimeBytes: fs.readFileSync(runtime.jar), upstreams: upstreams.filter(u => target.modules.includes(u.name)) });
    const validation = validateJar(result.bytes);
    const file = path.join(ROOT, 'dist', `Badlion-Client-${target.minecraft}-${target.loader}-${buildVersion}.jar`);
    fs.mkdirSync(path.dirname(file), { recursive: true }); fs.writeFileSync(file, result.bytes);
    writeJson(file.replace(/\.jar$/, '.report.json'), { ...result.report, sourceBuilds, validation, sha256: sha256(result.bytes), gameRuntimeVerified: false });
    console.log(`${target.minecraft}: ${sourceBuilds.length} source projects, ${validation.classes} classes, ${validation.entrypoints} entrypoints, one loader descriptor, no embedded JARs -> ${file}`);
  } catch (e) {
    writeJson(path.join(ROOT, 'build', `merge-failure-${target.minecraft}.json`), { error: e.message, conflicts: e.conflicts });
    console.error(`${target.minecraft}: ${e.message}`); process.exitCode = 1;
  }
}
