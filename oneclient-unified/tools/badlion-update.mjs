import { createHash, createPrivateKey, generateKeyPairSync, sign } from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { pathToFileURL } from 'node:url';
import { strFromU8, strToU8, unzipSync, zipSync } from 'fflate';

const INDEX = 'modrinth.index.json';
const MAX_CATALOG_BYTES = 1024 * 1024;
const MAX_ARCHIVE_BYTES = 64 * 1024 * 1024;
const SUPPORTED = JSON.parse(fs.readFileSync(new URL('../config/versions.json', import.meta.url)));

function hash(algorithm, bytes) {
  return createHash(algorithm).update(bytes).digest('hex');
}

function httpsDirectory(value) {
  const url = new URL(value);
  if (url.protocol !== 'https:' || url.username || url.password || url.search || url.hash) {
    throw new Error('Use an HTTPS release directory without credentials, query or fragment.');
  }
  if (!url.pathname.endsWith('/')) url.pathname += '/';
  return url;
}

export function writeAtomic(file, data) {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  const scratch = file + '.' + process.pid + '.tmp';
  try {
    fs.writeFileSync(scratch, data, { flag: 'wx' });
    fs.renameSync(scratch, file);
  } catch (error) {
    if (error.code !== 'EEXIST') fs.rmSync(scratch, { force: true });
    throw error;
  }
}

export function copyArtifact(file, bytes) {
  if (fs.existsSync(file)) {
    if (!fs.readFileSync(file).equals(bytes)) {
      throw new Error('Release asset already exists with different content: ' + file);
    }
  } else {
    writeAtomic(file, bytes);
  }
}

function readPack(bytes) {
  const archive = unzipSync(bytes);
  if (!archive[INDEX]) throw new Error('Bundle is missing ' + INDEX);
  const manifest = JSON.parse(strFromU8(archive[INDEX]));
  if (!manifest.name || !manifest.versionId || typeof manifest.enabled !== 'boolean'
      || typeof manifest.category !== 'string' || !Array.isArray(manifest.files)) {
    throw new Error('Invalid Badlion bundle manifest.');
  }
  return { archive, manifest };
}

export function keygen(privateFile, publicFile) {
  const { privateKey, publicKey } = generateKeyPairSync('ed25519');
  const pem = privateKey.export({ type: 'pkcs8', format: 'pem' });
  const raw = Buffer.from(publicKey.export({ format: 'jwk' }).x, 'base64url');
  if (path.resolve(privateFile) === path.resolve(publicFile) || fs.existsSync(publicFile)) {
    throw new Error('Choose a new, separate public-key file.');
  }
  fs.writeFileSync(privateFile, pem, { flag: 'wx', mode: 0o600 });
  fs.writeFileSync(publicFile, raw.toString('base64') + '\n', { flag: 'wx' });
}

// A stable ID lets the existing bundle updater identify a new file as an update.
export function putMod(pack, id, jar, baseUrl, output, previousPath) {
  if (!/^[a-z0-9][a-z0-9_-]{0,79}$/.test(id)) throw new Error('Invalid stable mod ID.');
  const name = path.basename(jar);
  if (!/^[a-zA-Z0-9][a-zA-Z0-9_.+-]{0,174}\.jar$/.test(name)) {
    throw new Error('Give the mod a simple .jar filename.');
  }
  const bytes = fs.readFileSync(jar);
  const metadata = unzipSync(bytes, { filter: entry => entry.name === 'fabric.mod.json' });
  if (!metadata['fabric.mod.json']) throw new Error('This JAR has no Fabric/Ornithe mod metadata.');
  const { archive, manifest } = readPack(fs.readFileSync(pack));
  const byId = manifest.files.find(file => file.id === id);
  const byPath = previousPath && manifest.files.find(file => file.path === previousPath);
  if (previousPath && (!byPath || byId && byId !== byPath)) {
    throw new Error('The replacement path must identify the same mod as its stable ID.');
  }
  const existing = byId ?? byPath;
  const target = 'mods/' + name;
  if (manifest.files.some(file => file !== existing && file.path === target)) {
    throw new Error('The bundle already contains a different mod with this filename.');
  }
  const relative = 'files/' + hash('sha256', bytes) + '/' + name;
  const entry = {
    ...existing,
    id,
    path: target,
    hashes: { sha1: hash('sha1', bytes), sha512: hash('sha512', bytes) },
    downloads: [new URL(relative, httpsDirectory(baseUrl)).href],
    fileSize: bytes.length,
    enabled: existing?.enabled ?? true,
  };
  if (existing) manifest.files[manifest.files.indexOf(existing)] = entry;
  else manifest.files.push(entry);
  copyArtifact(path.join(output, relative), bytes);
  archive[INDEX] = strToU8(JSON.stringify(manifest));
  writeAtomic(pack, zipSync(archive));
}

export function buildMods(packs, revision, privateFile, output) {
  if (!Number.isSafeInteger(revision) || revision <= 0) {
    throw new Error('The mod catalog revision must be a positive integer.');
  }
  const previousFile = path.join(output, 'mods.json');
  if (fs.existsSync(previousFile)) {
    const previous = JSON.parse(JSON.parse(fs.readFileSync(previousFile, 'utf8')).payload);
    if (revision <= previous.revision) throw new Error('Choose a newer mod catalog revision.');
  }
  const supported = new Map(SUPPORTED.map(entry => [entry.minecraft, entry.loader]));
  const coverage = new Set();
  const ids = new Set();
  const names = new Set();
  const bundles = [];
  for (const file of fs.readdirSync(packs).filter(name => name.endsWith('.mrpack')).sort()) {
    const bytes = fs.readFileSync(path.join(packs, file));
    if (bytes.length > MAX_ARCHIVE_BYTES) throw new Error('Bundle is too large: ' + file);
    const { manifest } = readPack(bytes);
    const minecraft = manifest.dependencies?.minecraft;
    const loaders = Object.keys(manifest.dependencies ?? {})
      .map(key => key.toLowerCase().replace(/[-_. ]/g, ''))
      .map(key => key === 'fabricloader' ? 'fabric' : key)
      .filter(key => key === 'fabric' || key === 'ornithe');
    const loader = minecraft === '1.8.9' && loaders[0] === 'fabric' ? 'ornithe' : loaders[0];
    if (loaders.length !== 1 || !supported.has(minecraft) || supported.get(minecraft) !== loader) {
      throw new Error('Unsupported Minecraft version or loader in ' + file);
    }
    const id = file.slice(0, -7).toLowerCase().replace(/[^a-z0-9_-]/g, '_');
    const bundleKey = minecraft + '/' + loader + '/' + manifest.name;
    if (!id || id.length > 120 || ids.has(id) || names.has(bundleKey)) {
      throw new Error('Invalid or duplicate bundle identity: ' + file);
    }
    ids.add(id);
    names.add(bundleKey);
    coverage.add(minecraft);
    const modHashes = new Set();
    for (const mod of manifest.files.filter(entry => entry.path?.startsWith('mods/'))) {
      const sha1 = mod.hashes?.sha1;
      if (!/^[a-f0-9]{40}$/.test(sha1) || !mod.downloads?.length
          || mod.downloads.some(url => new URL(url).protocol !== 'https:')) {
        throw new Error('Mod entry needs a SHA-1 and HTTPS downloads: ' + mod.path);
      }
      modHashes.add(sha1);
    }
    const sha256 = hash('sha256', bytes);
    copyArtifact(path.join(output, 'bundles', sha256 + '.mrpack'), bytes);
    bundles.push({
      id, minecraft, loader, sha256, size: bytes.length, mod_hashes: [...modHashes].sort(),
    });
  }
  const missing = [...supported.keys()].filter(version => !coverage.has(version));
  if (missing.length) throw new Error('Complete mod catalog is missing: ' + missing.join(', '));
  if (bundles.length > 256) throw new Error('The catalog may contain at most 256 bundles.');
  const payload = JSON.stringify({ channel: 'badlion-mods-v1', revision, bundles });
  const envelope = signedEnvelope(payload, privateFile);
  if (Buffer.byteLength(envelope) > MAX_CATALOG_BYTES) throw new Error('Mod catalog exceeds 1 MiB.');
  writeAtomic(previousFile, envelope);
}

function signedEnvelope(payload, privateFile) {
  const key = createPrivateKey(fs.readFileSync(privateFile));
  if (key.asymmetricKeyType !== 'ed25519') throw new Error('Use the Ed25519 mod signing key.');
  const signature = sign(null, Buffer.from(payload), key).toString('base64');
  return JSON.stringify({ payload, signature }) + '\n';
}

export function buildBeta(jars, privateFile, output, rolloutFile) {
  const supported = new Map(SUPPORTED.map(target => [target.minecraft, target.loader]));
  const builds = [];
  const rollout = rolloutFile ? JSON.parse(fs.readFileSync(rolloutFile, 'utf8')) : null;
  if (rollout && (!Number.isInteger(rollout.rolloutPercent) || rollout.rolloutPercent < 0 || rollout.rolloutPercent > 100
      || rollout.rolloutPercent > 0 && rollout.rolloutPercent < 100 && !/^[a-zA-Z0-9._-]{1,64}$/.test(rollout.rolloutSeed ?? '')
      || rollout.rolloutPercent < 100 && rollout.launcherReady !== true))
    throw new Error('Review rolloutPercent, rolloutSeed and launcherReady. Deploy the cohort-capable launcher before staging artifacts.');
  const readBuilds = directory => {
    const targets = new Map();
    for (const file of fs.readdirSync(directory).filter(name => name.endsWith('.jar')).sort()) {
    const filePath = path.join(directory, file);
    const size = fs.statSync(filePath).size;
    if (size < 1 || size > 1024 * 1024 * 1024) throw new Error('Invalid beta JAR size: ' + file);
    const bytes = fs.readFileSync(filePath);
    const archive = unzipSync(bytes, { filter: entry => entry.name === 'fabric.mod.json' });
    if (!archive['fabric.mod.json']) throw new Error('Missing beta client descriptor: ' + file);
    const descriptor = JSON.parse(strFromU8(archive['fabric.mod.json']));
    const target = descriptor.custom?.['oneclient-unified'];
    if (descriptor.id !== 'oneclient_unified' || !target || !supported.has(target.minecraft)
        || supported.get(target.minecraft) !== target.loader || targets.has(target.minecraft)) {
      throw new Error('Invalid or duplicate beta target: ' + file);
    }
    const sha256 = hash('sha256', bytes);
    copyArtifact(path.join(output, 'files', sha256 + '.jar'), bytes);
    targets.set(target.minecraft, { minecraft: target.minecraft, loader: target.loader, sha256, size });
    }
    return targets;
  };
  const candidates = readBuilds(jars);
  const fallback = rollout?.fallbackJars ? readBuilds(path.resolve(path.dirname(rolloutFile), rollout.fallbackJars)) : new Map();
  for (const [minecraft, build] of candidates) {
    builds.push(rollout ? {...build, rolloutPercent:rollout.rolloutPercent, ...(rollout.rolloutSeed ? {rolloutSeed:rollout.rolloutSeed} : {})} : build);
    if (rollout?.fallbackJars) {
      const previous = fallback.get(minecraft);
      if (!previous || previous.sha256 === build.sha256) throw new Error('A distinct fallback is required for every staged target.');
      builds.push({...previous, rolloutPercent:100});
    }
  }
  if (!builds.length) throw new Error('No beta client JARs found.');
  const payload = JSON.stringify({ channel: 'badlion-client-beta-v1', builds });
  const envelope = signedEnvelope(payload, privateFile);
  if (Buffer.byteLength(envelope) > MAX_CATALOG_BYTES) throw new Error('Beta catalog exceeds 1 MiB.');
  writeAtomic(path.join(output, 'beta.json'), envelope);
}

export function buildLauncher(version, installer, baseUrl, output) {
  if (!/^\d+\.\d+\.\d+(?:-[\w.-]+)?$/.test(version)) throw new Error('Use a SemVer launcher version.');
  const name = path.basename(installer);
  if (!name.endsWith('-setup.exe')) throw new Error('Use the signed NSIS installer, not the launcher executable.');
  const signature = fs.readFileSync(installer + '.sig', 'utf8').trim();
  if (!/^[a-zA-Z0-9+/]+={0,2}$/.test(signature) || !Buffer.from(signature, 'base64').toString().startsWith('untrusted comment:')) {
    throw new Error('The installer needs its cargo-packager .sig file.');
  }
  const bytes = fs.readFileSync(installer);
  const digest = hash('sha256', bytes);
  const releaseName = name.replace(/-setup\.exe$/, `-${bytes.length}-${digest}-setup.exe`);
  const relative = 'launcher/' + version + '/' + releaseName;
  const url = new URL(relative.split('/').map(encodeURIComponent).join('/'), httpsDirectory(baseUrl)).href;
  copyArtifact(path.join(output, relative), bytes);
  const manifest = { version, platforms: { 'windows-x86_64': { url, signature, format: 'nsis' } } };
  writeAtomic(path.join(output, 'launcher.json'), JSON.stringify(manifest, null, 2) + '\n');
}

function main([command, ...args]) {
  const commands = {
    keygen: { count: 2, run: keygen },
    'put-mod': { count: 5, optional: 1, run: putMod },
    mods: { count: 4, run: (packs, revision, ...rest) => buildMods(packs, Number(revision), ...rest) },
    beta: { count: 3, optional: 1, run: buildBeta },
    launcher: { count: 4, run: buildLauncher },
  };
  const spec = Object.hasOwn(commands, command) ? commands[command] : null;
  if (!spec || args.length < spec.count || args.length > spec.count + (spec.optional ?? 0)) {
    throw new Error([
      'keygen <private.pem> <public.txt>',
      'put-mod <pack.mrpack> <stable-mod-id> <mod.jar> <https-release-directory> <output-dir> [old-mods/path.jar]',
      'mods <pack-dir> <revision> <private.pem> <output-dir>',
      'beta <client-jar-dir> <private.pem> <private-output-dir> [rollout.json]',
      'launcher <version> <installer-setup.exe> <https-release-directory> <output-dir>',
    ].join('\n'));
  }
  spec.run(...args);
}

if (process.argv[1] && import.meta.url === pathToFileURL(path.resolve(process.argv[1])).href) {
  try {
    main(process.argv.slice(2));
  } catch (error) {
    console.error(error.message);
    process.exitCode = 1;
  }
}
