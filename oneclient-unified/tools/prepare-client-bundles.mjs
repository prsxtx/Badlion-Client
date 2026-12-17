import fs from 'node:fs';
import path from 'node:path';
import { createHash } from 'node:crypto';
import { strFromU8, strToU8, unzipSync, zipSync } from 'fflate';
import { ROOT, readJson, sha256 } from './common.mjs';
import { copyArtifact, writeAtomic } from './badlion-update.mjs';

const [packDirectory, buildVersion, releaseUrl, output, minecraft] = process.argv.slice(2);
if (!packDirectory || !/^\d+\.\d+\.\d+$/.test(buildVersion ?? '') || !output) {
  throw Error('Supply the pack directory, client build version, HTTPS release directory and asset directory');
}
const base = new URL(releaseUrl);
if (base.protocol !== 'https:' || base.username || base.password || base.search || base.hash || !base.pathname.endsWith('/')) {
  throw Error('Use an HTTPS release directory without credentials or query parameters');
}
const upstreams = readJson(path.join(ROOT, 'config/upstreams.json'));
const originalFiles = readJson(path.join(ROOT, 'config/bundle-mods.json'));
const targets = readJson(path.join(ROOT, 'config/versions.json')).filter(target => !minecraft || target.minecraft === minecraft);
if (!targets.length) throw Error('Unsupported Minecraft version: ' + minecraft);
const dependencyOverrides = readJson(path.join(ROOT, 'config/loader-dependency-overrides.json'));
const plans = [];

for (const target of targets) {
  const projects = upstreams.filter(project => target.modules.includes(project.name));
  const repositories = new Set(projects.map(project => project.upstream.replace('https://github.com/', '').replace(/\/$/, '').toLowerCase()));
  const titles = new Set(projects.flatMap(project => project.projectTitles.map(title => title.toLowerCase())));
  const integratedIds = new Set(originalFiles.filter(file => file.mc_version === target.minecraft
    && (repositories.has(file.source_repository?.toLowerCase()) || titles.has(file.project_title?.toLowerCase())))
    .map(file => file.id.toLowerCase()));
  const name = `Badlion-Client-${target.minecraft}-${target.loader}-${buildVersion}.jar`;
  const jar = path.join(ROOT, 'dist', name);
  const report = readJson(jar.replace(/\.jar$/, '.report.json'));
  const bytes = fs.readFileSync(jar);
  const hash = sha256(bytes);
  const compatibility = dependencyOverrides[target.minecraft];
  if (compatibility && !report.components.some(component =>
    component.id === compatibility.component.id && component.version === compatibility.component.version)) {
    throw Error('Review the component dependency override for ' + target.minecraft);
  }
  if (report.sha256 !== hash || !report.validation || report.sourceIntegrated !== true) {
    throw Error('Missing verified source integration report for ' + target.minecraft);
  }
  const asset = 'files/' + hash + '/' + name;
  const destination = path.join(output, asset);
  copyArtifact(destination, bytes);
  const replacement = {
    id: 'badlion-client', path: 'mods/' + name, enabled: true, hidden: true,
    hashes: {
      sha1: createHash('sha1').update(bytes).digest('hex'),
      sha512: createHash('sha512').update(bytes).digest('hex'),
    },
    downloads: [new URL(asset, base).href], fileSize: bytes.length,
  };

  const packs = fs.readdirSync(packDirectory).filter(file => file.endsWith(target.minecraft + '-' + target.loader + '.mrpack'));
  if (!packs.length) throw Error('No existing bundle for ' + target.minecraft);
  for (const file of packs) {
    const pack = path.join(packDirectory, file);
    const archive = unzipSync(fs.readFileSync(pack));
    const manifest = JSON.parse(strFromU8(archive['modrinth.index.json']));
    if (manifest.dependencies?.minecraft !== target.minecraft) throw Error('Bundle Minecraft version changed');
    const previous = manifest.files;
    const removed = previous.filter(entry => entry.path.startsWith('mods/') && integratedIds.has(entry.id?.toLowerCase()));
    manifest.files = previous.filter(entry => !(entry.path.startsWith('mods/')
      && (integratedIds.has(entry.id?.toLowerCase()) || entry.id === replacement.id)));
    manifest.files.push(replacement);
    manifest.versionId = buildVersion;
    archive['modrinth.index.json'] = strToU8(JSON.stringify(manifest));
    if (compatibility) {
      const file = 'overrides/config/fabric_loader_dependencies.json';
      const settings = archive[file] ? JSON.parse(strFromU8(archive[file])) : { version: 1, overrides: {} };
      if (settings.version !== 1 || !settings.overrides) throw Error('Unexpected dependency overrides in ' + pack);
      for (const [mod, kinds] of Object.entries(compatibility.overrides)) {
        const existing = settings.overrides[mod] ??= {};
        for (const [kind, dependencies] of Object.entries(kinds)) {
          existing[kind] = { ...existing[kind], ...dependencies };
        }
      }
      archive[file] = strToU8(JSON.stringify(settings, null, 2) + '\n');
    }
    plans.push({ pack, removed: removed.length, bytes: zipSync(archive, { mtime: new Date('2026-01-01T00:00:00Z') }) });
  }
}

for (const plan of plans) {
  writeAtomic(plan.pack, plan.bytes);
  console.log(path.basename(plan.pack) + ' updated with the integrated client, replaced ' + plan.removed + ' component entries');
}
