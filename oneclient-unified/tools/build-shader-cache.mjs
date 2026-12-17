import fs from 'node:fs';
import path from 'node:path';
import {execFileSync} from 'node:child_process';
import {ROOT, javaHome, readJson, sha256, writeJson} from './common.mjs';
import {normalizeRuntimeArguments} from './runtime-classpath.mjs';

const source = path.resolve(ROOT, '../mod-sources/mods/Polydium/src/main/java/org/polyfrost/polydium/client/perf/SpirvCache.java');
const fixture = path.join(ROOT, 'test/fixtures/stability/ShaderCacheTest.java');
const java = javaHome();
const report = path.join(ROOT, 'build/stability-57');
const baseline = readJson(path.join(ROOT, '../docs/titans-port/artifacts-latest.json'));
const original = fs.readFileSync(source, 'utf8');

// Only this file is built against the two un-obfuscated game APIs. Its 26.2
// branch uses the ShaderType rename in Polydium's stonecutter.gradle.kts.
function sourceFor(mc) {
    if (mc === '26.3') return original;
    const text = original.replace(/\/\/\? if >= 26\.3 \{[\s\S]*?\/\/\?\}(?: else \{\s*\/\*([\s\S]*?)\*\/\/\/\?\})?/g,
        (_,fallback) => fallback ?? '');
    if (!text.includes('Path file(String name, String source, ShaderType type)') || text.includes('includesDigest('))
        throw Error('Review Polydium source branches before compiling');
    return text.replace('import com.mojang.renderpearl.api.pipeline.ShaderSource;', '')
        .replace('com.mojang.renderpearl.api.pipeline.ShaderType', 'com.mojang.blaze3d.shaders.ShaderType');
}

for (const mc of ['26.2', '26.3']) {
    const dir = path.join(report, 'shaders', mc);
    fs.mkdirSync(dir, {recursive:true});
    const args = normalizeRuntimeArguments(readJson(path.join(ROOT, 'build/runtime-tests', mc, 'launch.json')).args);
    const client = baseline.versions.find(v => v.minecraft === mc).artifact;
    const cp = [args[args.indexOf('-cp')+1], client].join(path.delimiter);
    const file = path.join(dir,'SpirvCache.java');
    fs.writeFileSync(file, sourceFor(mc));
    const options = {windowsHide:true, cwd:dir};
    execFileSync(path.join(java,'bin/javac.exe'), ['--release','25','-proc:none','-cp',cp,'-d',dir,file,fixture], options);
    const className = 'org.polyfrost.polydium.client.perf.SpirvCache';
    const api = classpath => execFileSync(path.join(java,'bin/javap.exe'),
        ['-public', '-classpath',classpath,className],options).toString();
    if (api(dir) !== api(client)) throw Error('Shader cache API mismatch in ' + mc);
    const result = execFileSync(path.join(java,'bin/java.exe'), ['-cp',dir + path.delimiter + cp, 'ShaderCacheTest', dir],
        {...options,timeout:60000}).toString().trim();
    if (!result.includes('PASS:')) throw Error('Shader cache test failed for ' + mc);
    const output = path.join(dir,...className.split('.')) + '.class';
    writeJson(path.join(dir,'result.json'), {minecraft:mc, source, sourceSha256:sha256(original),
        output, sha256:sha256(fs.readFileSync(output)), apiUnchanged:true, result});
    console.log(mc, result);
}
