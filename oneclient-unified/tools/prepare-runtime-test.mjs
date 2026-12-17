import fs from 'node:fs';
import path from 'node:path';
import { unzipSync } from 'fflate';
import { ROOT, readJson, writeJson, download, javaHome } from './common.mjs';
import { safePath } from './merge.mjs';
import {muteTestInstance} from './runtime-test-options.mjs';
import {runtimeClasspath} from './runtime-classpath.mjs';

// An isolated, unauthenticated local development instance. No existing launcher profile is changed.
const minecraft = process.argv[2] || '26.3';
const legacy = minecraft === '1.8.9';
const instance = path.join(ROOT, 'build/runtime-tests', minecraft);
muteTestInstance(instance);
const cache = path.join(ROOT, '.cache/game');
const json = async url => { const r = await fetch(url); if (!r.ok) throw Error(`HTTP ${r.status}: ${url}`); return r.json(); };
const manifest = await json('https://piston-meta.mojang.com/mc/game/version_manifest_v2.json');
const entry = manifest.versions.find(v => v.id === minecraft);
if (!entry) throw Error(`No official Minecraft release ${minecraft}`);
const metadataFile = path.join(cache, 'versions', `${minecraft}.json`);
await download(entry.url, metadataFile, { hash: entry.sha1, algorithm: 'sha1' });
const metadata = readJson(metadataFile);
const loaders = await json('https://meta.fabricmc.net/v2/versions/loader');
const loader = loaders.find(l => l.stable)?.version;
if (!loader) throw Error('No stable Fabric loader');
const profile = await json(legacy
  ? `https://meta.ornithemc.net/v3/versions/gen2/fabric-loader/${minecraft}/${loader}/profile/json`
  : `https://meta.fabricmc.net/v2/versions/loader/${minecraft}/${loader}/profile/json`);
writeJson(path.join(instance, 'fabric-profile.json'), profile);
const legacyLibraryPatches = legacy ? await json(`https://meta.ornithemc.net/v3/versions/gen2/libraries/${minecraft}`) : [];
const game = path.join(cache, 'versions', `${minecraft}.jar`);
await download(metadata.downloads.client.url, game, { hash: metadata.downloads.client.sha1, algorithm: 'sha1' });

function allowed(rules) {
  if (!rules) return true;
  let allow = false;
  for (const rule of rules) {
    const os = rule.os;
    const matches = (!os || ((!os.name || os.name === 'windows') && (!os.arch || ['x86_64', 'amd64'].includes(os.arch)) && (!os.version || new RegExp(os.version).test('10.0'))))
      && (!rule.features || Object.values(rule.features).every(v => v === false));
    if (matches) allow = rule.action === 'allow';
  }
  return allow;
}
const classpath = [], jobs = [];
const natives = path.join(instance, 'natives'); fs.mkdirSync(natives, { recursive: true });
const libraries = new Map();
for (const lib of [...metadata.libraries, ...legacyLibraryPatches, ...profile.libraries]) libraries.set(lib.name.split(':').filter((_, i) => i !== 2).join(':'), lib);
for (const lib of libraries.values()) {
  if (!allowed(lib.rules)) continue;
  // The official legacy OneConfig development build excludes LWJGL 2; Pylon supplies its replacement.
  if (legacy && lib.name.startsWith('org.lwjgl.lwjgl:')) continue;
  if (legacy && /^(io.netty:netty-all:|com.mojang:netty:)/.test(lib.name)) continue;
  const [group, name, version] = lib.name.split(':');
  const artifact = lib.downloads ? lib.downloads.artifact : {
    path: `${group.replaceAll('.', '/')}/${name}/${version}/${name}-${version}.jar`,
    url: `${lib.url || 'https://libraries.minecraft.net/'}${group.replaceAll('.', '/')}/${name}/${version}/${name}-${version}.jar`, sha1: lib.sha1,
  };
  if (artifact) {
    const file = path.join(cache, 'libraries', artifact.path);
    classpath.push(file);
    jobs.push(async () => { await download(artifact.url, file, { hash: artifact.sha1, algorithm: 'sha1' }); });
  }
  const classifier = lib.natives?.windows?.replace('${arch}', '64');
  const nativeArtifact = classifier && lib.downloads?.classifiers?.[classifier];
  if (nativeArtifact) jobs.push(async () => {
    const jar = path.join(cache, 'libraries', nativeArtifact.path);
    await download(nativeArtifact.url, jar, { hash: nativeArtifact.sha1, algorithm: 'sha1' });
    for (const [name, bytes] of Object.entries(unzipSync(fs.readFileSync(jar)))) if (/\.(dll|so|dylib)$/.test(name)) {
      safePath(name); const target = path.join(natives, name); fs.mkdirSync(path.dirname(target), { recursive: true }); fs.writeFileSync(target, bytes);
    }
  });
}
const assetIndexFile = path.join(cache, 'assets/indexes', `${metadata.assetIndex.id}.json`);
await download(metadata.assetIndex.url, assetIndexFile, { hash: metadata.assetIndex.sha1, algorithm: 'sha1' });
const assets = readJson(assetIndexFile);
for (const asset of Object.values(assets.objects)) jobs.push(() => download(`https://resources.download.minecraft.net/${asset.hash.slice(0, 2)}/${asset.hash}`, path.join(cache, 'assets/objects', asset.hash.slice(0, 2), asset.hash), { hash: asset.hash, algorithm: 'sha1' }));

const bundles = readJson(path.join(ROOT, 'config/bundle-mods.json'));
const dependencies = bundles.filter(b => b.mc_version === minecraft && /(?:fabric-api-|fabric-language-kotlin-|notenoughcrashes-|ornithe-standard-libraries-|pylon-)/i.test(b.path));
const seen = new Set();
for (const dep of dependencies) {
  if (seen.has(dep.sha1)) continue; seen.add(dep.sha1);
  jobs.push(() => download(dep.downloads[0], path.join(instance, 'mods', path.basename(dep.path)), { hash: dep.sha1, algorithm: 'sha1' }));
}
console.log(`Preparing Minecraft ${minecraft}, Fabric ${loader}, ${jobs.length} verified library/asset downloads`);
let completed = 0;
async function worker() {
  while (jobs.length) {
    await jobs.shift()(); completed++;
    if (completed % 1000 === 0) console.log(`Verified ${completed} files`);
  }
}
await Promise.all(Array.from({ length: 10 }, worker));
classpath.push(game);
const args = ['-Xmx2G', '--enable-native-access=ALL-UNNAMED', `-Djava.library.path=${natives}`,
  `-Dorg.lwjgl.system.SharedLibraryExtractPath=${path.join(instance, 'native-runtime')}`,
  ...(profile.arguments?.jvm ?? []).filter(a => typeof a === 'string'),
  '-cp', runtimeClasspath(classpath).join(path.delimiter), profile.mainClass,
  '--username', 'UnifiedLocalTest', '--uuid', '00000000000040008000000000000001', '--accessToken', '0', '--userType', 'legacy',
  '--version', minecraft, '--gameDir', instance, '--assetsDir', path.join(cache, 'assets'), '--assetIndex', metadata.assetIndex.id,
  '--versionType', 'release', '--width', '854', '--height', '480'];
if (legacy) args.push('--userProperties', '{}');
const runtimeJava = !legacy && minecraft.startsWith('1.21.') && fs.existsSync('C:/Program Files/Java/jdk-21/bin/java.exe') ? 'C:/Program Files/Java/jdk-21' : javaHome();
writeJson(path.join(instance, 'launch.json'), { java: path.join(runtimeJava, 'bin/java'), args, cwd: instance, minecraft, loader, authentication: 'local-development-only' });
console.log(`Prepared isolated runtime test: ${instance}`);
