import fs from 'node:fs';
import path from 'node:path';
import {unzipSync,zipSync,strFromU8,strToU8} from 'fflate';
import {ROOT,readJson,writeJson,sha256} from './common.mjs';
import {successfulBuilds} from './build-reports.mjs';
import {validateJar} from './validate-jar.mjs';

// Reuse the verified compiled release for untouched modules after build-cache cleanup.
// Replace the selected modules and retain the verified release's remaining dependencies.
const baseVersion = process.argv[2] ?? '0.1.14', version = process.argv[3] ?? '0.1.15';
const capesOnly = process.argv[4] === '--capes-only';
const mainMenuOnly = process.argv[4] === '--main-menu-only';
const selectedModules = capesOnly ? [] : mainMenuOnly ? ['PolyPlus'] : process.argv[4]?.split(',') ?? ['PolyPlus', 'PolyNametag'];
const prefixes = new Map([
    ['PolyPlus', 'org/polyfrost/polyplus/'],
    ['PolyNametag', 'org/polyfrost/polynametag/'],
    ['OverflowParticles', 'org/polyfrost/overflowparticles/'],
    ['VanillaHUD', 'org/polyfrost/vanillahud/'],
    ['OneConfig', 'org/polyfrost/oneconfig/'],
]);
if (selectedModules.some(module => !prefixes.has(module))) throw Error('Unknown overlay module');

function matchesClass(name, module) {
    if (!name.startsWith(prefixes.get(module)) || !name.endsWith('.class')) return false;
    if (mainMenuOnly) {
        return /\/client\/gui\/(?:ComposableSingletons\$)?(?:PolyPlusMainMenuScreen|SocialPrimitives)(?:Kt)?(?:\$[^/]*)?\.class$/.test(name);
    }
    if (module !== 'OneConfig') return true;
    return /\/(?:ExternalSounds|McResourceFont)(?:\$[^/]*)?\.class$/.test(name);
}

function extractModuleClasses(bytes, module, classes) {
    const files = unzipSync(bytes, {filter: e =>
        e.name === 'fabric.mod.json' || e.name.endsWith('.jar') ||
        matchesClass(e.name, module)});
    for (const [name, content] of Object.entries(files)) {
        if (matchesClass(name, module)) classes[name] = content;
    }
    const meta = files['fabric.mod.json'] && JSON.parse(strFromU8(files['fabric.mod.json']));
    for (const jar of meta?.jars ?? []) {
        if (!files[jar.file]) throw Error('Missing dependency ' + jar.file);
        extractModuleClasses(files[jar.file], module, classes);
    }
}
if (![baseVersion,version].every(v=>/^\d+\.\d+\.\d+$/.test(v)) || baseVersion===version) throw Error('Distinct valid base/output versions required');
const release = readJson(path.join(ROOT,`../docs/titans-port/client-${baseVersion}-release.json`));
const runtimeBytes = capesOnly || mainMenuOnly ? null : fs.readFileSync(readJson(path.join(ROOT,'build/runtime/classpath.json')).jar);
const bridge = runtimeBytes ? unzipSync(runtimeBytes, {filter:e=>e.name.endsWith('.class')}) : {};
const capeAssets = {};
if (capesOnly) {
    const source = path.resolve(ROOT, '../integrations/titans/src');
    const assetRoot = path.join(source, 'main/resources/assets/adin');
    const clientCatalog = path.join(assetRoot, 'capes/catalog.json');
    const serviceCatalog = path.join(source, 'service/cosmetics/catalog.json');
    const allowed = new Set(readJson(serviceCatalog).capes);
    capeAssets['assets/adin/capes/catalog.json'] = fs.readFileSync(clientCatalog);
    capeAssets['META-INF/badlion/titans/catalog.json'] = fs.readFileSync(serviceCatalog);
    for (const cape of readJson(clientCatalog).capes) {
        if (!cape.id.startsWith('collection/imported_')) continue;
        if (!allowed.has(cape.id) || !cape.frames.length) throw Error('Incomplete new cape ' + cape.id);
        for (const frame of cape.frames) {
            if (!/^adin:textures\/cape\/collections\/imported_[a-z0-9_]+\/\d{3}\.png$/.test(frame)) {
                throw Error('Invalid cape texture path ' + frame);
            }
            const relative = frame.slice('adin:'.length);
            capeAssets['assets/adin/' + relative] = fs.readFileSync(path.join(assetRoot, relative));
        }
    }
}
const minecraft = process.argv[5];
const targets = readJson(path.join(ROOT,'config/versions.json')).filter(target => !minecraft || target.minecraft === minecraft);
if (!targets.length) throw Error('Unknown Minecraft version');
for (const target of targets) {
    const name = `Badlion-Client-${target.minecraft}-${target.loader}`;
    const baseFile = path.join(ROOT,'dist',`${name}-${baseVersion}.jar`);
    const baseBytes = fs.readFileSync(baseFile);
    if (sha256(baseBytes) !== release.versions.find(v=>v.minecraft===target.minecraft)?.sha256) throw Error('Unverified base '+target.minecraft);
    const fresh = {},inputs=[];
    for(const module of selectedModules){
        const compiled=successfulBuilds(target.minecraft).get(module);
        if(!compiled)throw Error('Missing fresh '+module+' artifact '+target.minecraft);
        const classes = {};
        for (const artifact of compiled.files) {
            const bytes = fs.readFileSync(artifact);
            extractModuleClasses(bytes, module, classes);
            inputs.push({module,artifact,sha256:sha256(bytes)});
        }
        if (!Object.keys(classes).length) throw Error('Missing classes for ' + module);
        Object.assign(fresh, classes);
    }
    if (mainMenuOnly) {
        for (const required of ['PolyPlusMainMenuScreen.class', 'PolyPlusMainMenuScreenKt.class', 'SocialPrimitivesKt.class']) {
            if (!fresh['org/polyfrost/polyplus/client/gui/' + required]) throw Error('Main menu class absent: ' + required);
        }
    } else if (!capesOnly && !fresh['org/polyfrost/polyplus/client/titans/TitansCosmeticAccounts.class']) throw Error('UUID binder absent');
    const files = unzipSync(baseBytes);
    const replaced = new Set();
    for (const name of Object.keys(files)) {
        if (selectedModules.some(module => matchesClass(name, module))) {delete files[name];replaced.add(name);}
    }
    for (const [name,bytes] of Object.entries({...fresh,...bridge})) {files[name]=bytes;replaced.add(name);}
    Object.assign(files, capeAssets);
    const descriptor = JSON.parse(strFromU8(files['fabric.mod.json']));
    if (!descriptor.version.includes(`unified.${baseVersion}.`)) throw Error('Unexpected base descriptor');
    descriptor.version = descriptor.version.replace(`unified.${baseVersion}.`,`unified.${version}.`);
    if (descriptor.custom?.['oneclient-unified']) {
        const meta=descriptor.custom['oneclient-unified'];
        if (meta.buildVersion) meta.buildVersion=version;
    }
    files['fabric.mod.json']=strToU8(JSON.stringify(descriptor,null,2));
    const output=zipSync(files,{level:6,mtime:new Date('2026-01-01T00:00:00Z')});
    const validation=validateJar(output);
    const report=readJson(baseFile.replace(/\.jar$/,'.report.json'));
    const outputFile=path.join(ROOT,'dist',`${name}-${version}.jar`);
    fs.writeFileSync(outputFile + '.building', output);
    fs.renameSync(outputFile + '.building', outputFile);
    writeJson(outputFile.replace(/\.jar$/,'.report.json'),{
        ...report,validation,sha256:sha256(output),gameRuntimeVerified:false,
        incrementalSourceBuild:{baseVersion,baseSha256:sha256(baseBytes),
            modules:inputs,
            ...(capesOnly ? {capeAssets:Object.keys(capeAssets).length} : {}),
            ...(runtimeBytes ? {runtimeSha256:sha256(runtimeBytes)} : {}),
            replacedClassEntries:replaced.size,
            otherCompiledComponentsPreserved:true},
    });
    const detail = capesOnly ? `${Object.keys(capeAssets).length} cape resources`
        : mainMenuOnly ? `the main menu, ${replaced.size} class entries`
        : `${selectedModules.join(', ')} and runtime, ${replaced.size} class entries`;
    console.log(`${target.minecraft}: updated verified ${baseVersion} to ${version} with ${detail}`);
}
