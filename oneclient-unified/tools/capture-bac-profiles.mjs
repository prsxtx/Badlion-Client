import fs from 'node:fs';
import path from 'node:path';
import { createHash, createPublicKey, verify } from 'node:crypto';
import { spawn } from 'node:child_process';
import { unzipSync, strFromU8 } from 'fflate';
import { ROOT, readJson, sha256, writeJson, walk, download, javaHome } from './common.mjs';
import { muteTestInstance } from './runtime-test-options.mjs';
import { normalizeRuntimeArguments } from './runtime-classpath.mjs';

const args = process.argv.slice(2);
const exportRuntime = args.includes('--runtime-profile');
const useDefaultBundles = args.includes('--default-bundles');
const useVanillaMenu = args.includes('--26.3-vanilla-menu');
const graphics = args.find(arg => arg.startsWith('--graphics='))?.slice('--graphics='.length);
const readySeconds = Number(args.find(arg => arg.startsWith('--stable-seconds='))?.slice('--stable-seconds='.length) ?? 0);
if (graphics && !['opengl', 'vulkan'].includes(graphics)) throw Error('Expected opengl or vulkan');
if (!Number.isInteger(readySeconds) || readySeconds < 0 || readySeconds > 60) throw Error('Expected 0 to 60 stable seconds');
const [candidateArgument, releaseArgument, selectedVersion] = args.filter(arg => !arg.startsWith('--'));
if (!candidateArgument || !releaseArgument) {
    throw Error('Usage: capture-bac-profiles.mjs <candidate-dir> <verified-release-dir> [minecraft] [--runtime-profile] [--default-bundles] [--graphics=opengl|vulkan] [--stable-seconds=0..60] [--26.3-vanilla-menu]');
}
const candidateRoot = path.resolve(candidateArgument);
const releaseRoot = path.resolve(releaseArgument);
const captureFolder = (exportRuntime ? 'reference-capture-runtime' : 'reference-capture') + (useVanillaMenu ? '-vanilla-menu' : '');
const output = path.join(candidateRoot, graphics ? `${captureFolder}-${graphics}` : captureFolder);
const candidates = readJson(path.join(candidateRoot, 'artifacts.json'));
if (candidates.published || candidates.versions.length !== 7) throw Error('Expected the seven unpublished client candidates');
const knownRelease = readJson(path.join(releaseRoot, 'published.json'));
const catalogBytes = fs.readFileSync(path.join(releaseRoot, 'public/mods.json'));
if (!knownRelease.published || sha256(catalogBytes) !== knownRelease.catalogSha256) throw Error('The baseline must match a published receipt');
const catalog = JSON.parse(strFromU8(catalogBytes));
const publicKeyFile = path.resolve(ROOT, '../integrations/badlion-anticheat/shared/src/main/resources/META-INF/badlion/bac/release-public.txt');
const catalogPin = fs.readFileSync(publicKeyFile, 'utf8').trim().split(/\r?\n/, 1)[0].trim();
const signingKey = createPublicKey({ key: { kty: 'OKP', crv: 'Ed25519', x: Buffer.from(catalogPin, 'base64').toString('base64url') }, format: 'jwk' });
if (!verify(null, Buffer.from(catalog.payload), signingKey, Buffer.from(catalog.signature, 'base64'))) throw Error('Baseline catalog signature is invalid');
const bundles = JSON.parse(catalog.payload).bundles;
const launcher = path.join(process.env.APPDATA, 'Badlion Client/Badlion/metadata');
const caches = new Map();
for (const directory of [path.join(launcher, 'packages/mods'), path.join(ROOT, '.cache/runtime-test-inputs'), path.join(releaseRoot, 'public/files')]) {
    for (const file of walk(directory, item => item.name.endsWith('.jar'))) {
        const key = path.basename(file).toLowerCase();
        if (!caches.has(key)) caches.set(key, []);
        caches.get(key).push(file);
    }
}

async function digest(file, algorithm = 'sha256') {
    const hash = createHash(algorithm);
    for await (const chunk of fs.createReadStream(file)) hash.update(chunk);
    return hash.digest('hex');
}

function stage(source, destination) {
    try { fs.linkSync(source, destination); }
    catch (error) {
        if (!['EXDEV', 'EPERM', 'EACCES', 'ENOTSUP'].includes(error.code)) throw error;
        fs.copyFileSync(source, destination, fs.constants.COPYFILE_EXCL);
    }
}

async function resolveMod(entry, name) {
    const expected = entry.hashes.sha512;
    if (!/^[a-f0-9]{128}$/.test(expected)) throw Error(`Missing SHA-512 for ${name}`);
    for (const file of caches.get(name.toLowerCase()) ?? []) {
        if (await digest(file, 'sha512') === expected) return file;
    }
    const url = new URL(entry.downloads[0]);
    if (url.protocol !== 'https:') throw Error(`Unexpected download transport for ${name}`);
    return download(url, path.join(output, 'verified-mods', expected, name), { hash: expected, algorithm: 'sha512' });
}

async function stageNativeClassifiers(version, natives) {
    const cache = path.join(ROOT, '.cache/game');
    const metadata = readJson(path.join(cache, 'versions', `${version}.json`));
    for (const library of metadata.libraries) {
        const classifier = library.natives?.windows?.replace('${arch}', '64');
        const artifact = classifier && library.downloads?.classifiers?.[classifier];
        if (!artifact) continue;
        const bytes = fs.readFileSync(await download(artifact.url, path.join(cache, 'libraries', artifact.path), { hash: artifact.sha1, algorithm: 'sha1' }));
        for (const [name, content] of Object.entries(unzipSync(bytes))) {
            if (/^[A-Za-z0-9._-]+\.dll$/i.test(name)) fs.writeFileSync(path.join(natives, name), content);
        }
    }
}

function verifiedBundle(version, preset) {
    const bundle = bundles.find(item => item.minecraft === version && item.id.startsWith(`${preset}-`));
    if (!bundle) throw Error(`Missing verified ${preset} bundle for ${version}`);
    return readVerifiedBundle(bundle);
}

function readVerifiedBundle(bundle) {
    const pack = fs.readFileSync(path.join(releaseRoot, 'public/bundles', `${bundle.sha256}.mrpack`));
    if (sha256(pack) !== bundle.sha256) throw Error(`Bundle checksum changed for ${bundle.id}`);
    const entries = unzipSync(pack);
    return { bundle, entries, manifest: JSON.parse(strFromU8(entries['modrinth.index.json'])) };
}

function captureBundles(version) {
    const performance = verifiedBundle(version, 'performance');
    if (!useDefaultBundles) return performance;
    const files = new Map();
    const entries = {};
    for (const bundle of bundles.filter(bundle => bundle.minecraft === version)) {
        const verified = readVerifiedBundle(bundle);
        if (!verified.manifest.enabled) continue;
        for (const file of verified.manifest.files.filter(file => file.enabled && file.path.startsWith('mods/'))) {
            const previous = files.get(file.path);
            if (previous && previous.hashes.sha512 !== file.hashes.sha512) {
                throw Error(`Default bundles disagree on ${file.path} for ${version}`);
            }
            files.set(file.path, file);
        }
        Object.assign(entries, verified.entries);
    }
    const defaults = [...files.values()].map(file => {
        const name = file.path.slice('mods/'.length);
        if (!/^[^/\\]+\.jar$/.test(name)) throw Error(`Invalid default mod path: ${file.path}`);
        const normalized = name.replace(/[^A-Za-z0-9_.+\-]/g, '_').replace(/^[^A-Za-z0-9]+/, '');
        if (!/^[A-Za-z0-9][A-Za-z0-9_.+\-]{0,149}$/.test(normalized)) throw Error(`Invalid BAC mod filename: ${name}`);
        return { ...file, sourceName: name, path: `mods/${normalized}` };
    });
    if (new Set(defaults.map(file => file.path.toLowerCase())).size !== defaults.length) {
        throw Error(`Default bundles contain conflicting BAC filenames for ${version}`);
    }
    return { ...performance, entries, manifest: { ...performance.manifest, files: defaults } };
}

async function capture(candidate) {
    const version = candidate.minecraft;
    const previousPath = path.join(output, `${version}.json`);
    if (fs.existsSync(previousPath)) {
        const previous = readJson(previousPath);
        if (previous.candidateSha256 === candidate.sha256 && Boolean(previous.defaultBundles) === useDefaultBundles
                && (!useDefaultBundles || previous.catalogSha256 === sha256(catalogBytes))
                && (previous.stableSeconds ?? 0) >= readySeconds && fs.existsSync(previous.draft)
                && await digest(previous.draft) === previous.draftSha256) {
            console.log(`${version}: reused the verified reference capture`);
            return;
        }
    }
    const { bundle, entries, manifest } = captureBundles(version);
    if (await digest(candidate.artifact) !== candidate.sha256) throw Error(`Artifact checksum changed for ${version}`);
    const launch = readJson(path.join(ROOT, `build/runtime-tests/${version}/launch.json`));
    if (manifest.dependencies.minecraft !== version || manifest.dependencies['fabric-loader'] !== launch.loader) {
        throw Error(`Runtime metadata does not match ${version}`);
    }
    fs.mkdirSync(output, { recursive: true });
    const instance = fs.mkdtempSync(path.join(output, `${version}-`));
    const mods = path.join(instance, 'mods');
    const natives = path.join(instance, 'natives');
    fs.mkdirSync(mods, { recursive: true });
    fs.mkdirSync(natives);
    let clientEntries = 0;
    const omittedMods = [];
    for (const entry of manifest.files) {
        if (!/^mods\/[a-zA-Z0-9_.+\-]+\.jar$/.test(entry.path)) throw Error(`Unexpected manifest path: ${entry.path}`);
        if (knownRelease.revision === 54 && version === '26.3' && entry.path === 'mods/iris-fabric-1.11.7+mc26.3.jar') {
            // Iris fails bytecode verification with the current 26.3 performance bundle.
            omittedMods.push(entry.path);
            continue;
        }
        if (entry.id === 'badlion-client') {
            stage(candidate.artifact, path.join(mods, path.basename(candidate.artifact)));
            clientEntries++;
        } else {
            const name = path.basename(entry.path);
            stage(await resolveMod(entry, entry.sourceName ?? name), path.join(mods, name));
        }
    }
    if (clientEntries !== 1) throw Error(`Expected one client in the ${version} bundle`);
    if (!useDefaultBundles && version !== '1.8.9' && !manifest.files.some(entry => /\/notenoughcrashes-[^/]+\.jar$/i.test(entry.path))) {
        const utility = verifiedBundle(version, 'utility');
        const dependency = utility.manifest.files.find(entry => /^mods\/notenoughcrashes-[a-zA-Z0-9_.+\-]+\.jar$/i.test(entry.path));
        if (!dependency) throw Error(`Missing the pinned NotEnoughCrashes dependency for ${version}`);
        const name = path.basename(dependency.path);
        stage(await resolveMod(dependency, name), path.join(mods, name));
    }
    for (const [name, bytes] of Object.entries(entries)) {
        const match = /^(?:overrides|client-overrides)\/(config\/[a-zA-Z0-9_.+\/-]+)$/.exec(name);
        if (!match || name.endsWith('/') || match[1].split('/').includes('..')) continue;
        const destination = path.join(instance, match[1]);
        fs.mkdirSync(path.dirname(destination), { recursive: true });
        fs.writeFileSync(destination, bytes);
    }
    muteTestInstance(instance, output);
    const vanillaMenu = version === '26.3' && useVanillaMenu;
    if (vanillaMenu) {
        const menuConfig = path.join(instance, 'config/polyplus-mainmenu.json');
        const previous = fs.existsSync(menuConfig) ? readJson(menuConfig) : {};
        writeJson(menuConfig, { ...previous, migratedFromLegacyConfig: true, useVanillaMainMenu: true });
    }
    if (graphics) fs.appendFileSync(path.join(instance, 'options.txt'), `preferredGraphicsBackend:"${graphics}"\n`);
    await stageNativeClassifiers(version, natives);
    const args = normalizeRuntimeArguments(launch.args)
        .filter(arg => !arg.startsWith('-Djava.library.path=') && !arg.startsWith('-Dorg.lwjgl.system.SharedLibraryExtractPath='));
    args[args.indexOf('--gameDir') + 1] = instance;
    args.unshift('-Dbadlion.integrity.exportStartProfile=true', `-Djava.library.path=${natives}`);
    if (exportRuntime) args.unshift('-Dbadlion.integrity.exportRuntimeFingerprint=true');
    const java = path.join(javaHome(), 'bin/java.exe');
    const draft = path.join(instance, 'config/badlion-bac-start-profile.properties');
    const log = path.join(instance, 'process.log');
    const fd = fs.openSync(log, 'w');
    console.log(`${version}: starting isolated client with ${manifest.files.length} mods`);
    const child = spawn(java, args, { cwd: instance, windowsHide: true, stdio: ['ignore', fd, fd] });
    fs.closeSync(fd);
    let childError;
    child.once('error', error => { childError = error; });
    const closed = new Promise(resolve => child.once('close', resolve));
    try {
        let readyAt = -1;
        for (let time = 0; time < 150 && child.exitCode === null && child.signalCode === null && !childError; time++) {
            const clientLog = fs.readFileSync(log, 'utf8');
            const renderer = clientLog.match(/Using graphics backend ([^,\r\n]+)/)?.[1];
            const menuReady = vanillaMenu ? /Warmed the OneConfig UI/.test(clientLog)
                : /OneConfig (?:GL|native GUI) renderer ready/.test(clientLog);
            if (fs.existsSync(draft) && menuReady) {
                const observed = renderer?.toLowerCase() ?? (/OneConfig GL renderer ready|Backend library: LWJGL /.test(clientLog) ? 'opengl' : undefined);
                if (graphics && observed !== graphics) throw Error(`Expected ${graphics}, observed ${observed ?? 'no backend'}`);
                if (readyAt < 0) readyAt = time;
                if (time - readyAt < readySeconds) {
                    await new Promise(resolve => setTimeout(resolve, 1000));
                    continue;
                }
                const text = fs.readFileSync(draft, 'utf8');
                if (!text.includes(`file.oneclient_unified=${candidate.sha256}`) || !text.split(/\r?\n/).includes(`minecraft=${version}`)
                        || !text.includes('file.bac.launch-options=')) throw Error(`Unexpected draft content for ${version}`);
                if (exportRuntime && !['version', 'executable', 'vm-library', 'modules'].every(
                    key => text.split(/\r?\n/).some(line => line.startsWith(`file.bac.runtime.${key}=`)))) {
                    throw Error(`Incomplete runtime fingerprint for ${version}`);
                }
                const evidence = { version, bundle: bundle.id, baselineSha256: bundle.sha256, candidateSha256: candidate.sha256,
                    draft, draftSha256: await digest(draft), log, instance, omittedMods, renderer: observed, vanillaMenu,
                    stableSeconds: readySeconds, authenticating: false, defaultBundles: useDefaultBundles };
                if (useDefaultBundles) {
                    evidence.defaultModFiles = manifest.files;
                    evidence.catalogSha256 = sha256(catalogBytes);
                }
                writeJson(previousPath, evidence);
                console.log(`${version}: captured ${text.match(/^file\./gm).length} file fingerprints`);
                return;
            }
            await new Promise(resolve => setTimeout(resolve, 1000));
        }
        const status = child.exitCode !== null ? `exit ${child.exitCode}` : child.signalCode ?? 'deadline';
        const draftStatus = fs.existsSync(draft) ? 'draft present' : 'draft absent';
        throw childError ?? Error(`No completed ${version} capture (${status}, ${draftStatus}). See ${log}`);
    } finally {
        if (child.exitCode === null && child.signalCode === null && !childError) child.kill();
        await closed;
    }
}

const queue = candidates.versions.filter(candidate => !selectedVersion || candidate.minecraft === selectedVersion);
if (!queue.length) throw Error('Unknown Minecraft version');
const failures = [];
await Promise.all(Array.from({ length: Math.min(2, queue.length) }, async () => {
    while (queue.length) {
        const candidate = queue.shift();
        try { await capture(candidate); }
        catch (error) { failures.push(candidate.minecraft); console.error(error.message); }
    }
}));
if (failures.length) process.exitCode = 1;
