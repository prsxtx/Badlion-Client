import fs from 'node:fs';
import path from 'node:path';
import {execFileSync} from 'node:child_process';
import {unzipSync} from 'fflate';
import {ROOT, readJson, writeJson, sha256} from './common.mjs';

const [base, version] = process.argv.slice(2);
if (![base, version].every(v => /^0\.1\.\d+$/.test(v)) || base === version) throw Error('Expected distinct base and output versions');
const release = readJson(path.join(ROOT, `../docs/titans-port/client-${base}-release.json`));
const built = readJson(path.join(ROOT, 'build/source-builds-PolySprint-all.json'))[0];
if (built.status !== 'built') throw Error('PolySprint build did not complete');
const className = 'org/polyfrost/polysprint/mixins/Mixin_NoJumpDelay.class';
const configName = 'mixins.polysprint.json';
for (const target of readJson(path.join(ROOT, 'config/versions.json'))) {
    const stem = `Badlion-Client-${target.minecraft}-${target.loader}`;
    const input = path.join(ROOT, 'dist', `${stem}-${base}.jar`);
    const expected = release.versions.find(v => v.minecraft === target.minecraft);
    if (sha256(fs.readFileSync(input)) !== expected.sha256) throw Error('Unverified baseline: ' + target.minecraft);
    const previous = unzipSync(fs.readFileSync(input), {filter: e => ['fabric.mod.json', configName].includes(e.name)});
    const descriptor = JSON.parse(Buffer.from(previous['fabric.mod.json']).toString());
    descriptor.version = descriptor.version.replace(`unified.${base}.`, `unified.${version}.`);
    descriptor.custom['oneclient-unified'].buildVersion = version;
    const mixins = JSON.parse(Buffer.from(previous[configName]).toString());
    if (mixins.client.includes('Mixin_NoJumpDelay')) throw Error('Feature already present');
    mixins.client.push('Mixin_NoJumpDelay');
    const replacement = {
        'fabric.mod.json': Buffer.from(JSON.stringify(descriptor, null, 2) + '\n'),
        [configName]: Buffer.from(JSON.stringify(mixins, null, 2) + '\n'),
    };
    const inputs = [];
    for (const artifact of built.artifacts[target.minecraft]) {
        const bytes = fs.readFileSync(artifact);
        const selected = unzipSync(bytes, {filter: e => e.name === className || e.name.endsWith('refmap.json')});
        if (Object.keys(selected).some(n => n.endsWith('refmap.json'))) throw Error('Review the new refmap before packaging');
        Object.assign(replacement, selected);
        inputs.push({module: 'PolySprint', artifact, sha256: sha256(bytes)});
    }
    if (!replacement[className]) throw Error('Missing compiled no jump delay mixin');
    const work = path.join(ROOT, 'build/no-jump-delay', version, target.minecraft);
    for (const [name, bytes] of Object.entries(replacement)) {
        const file = path.join(work, name); fs.mkdirSync(path.dirname(file), {recursive: true}); fs.writeFileSync(file, bytes);
    }
    const output = path.join(ROOT, 'dist', `${stem}-${version}.jar`);
    fs.copyFileSync(input, output + '.building');
    execFileSync('C:/Program Files/7-Zip/7z.exe', ['a', '-tzip', '-mx=6', '-mmt=2', '-bso0', '-bsp0', output + '.building', ...Object.keys(replacement)], {cwd: work, windowsHide: true});
    fs.renameSync(output + '.building', output);
    const report = readJson(input.replace(/\.jar$/, '.report.json'));
    report.sha256 = report.validation.sha256 = sha256(fs.readFileSync(output));
    let classes = 0; unzipSync(fs.readFileSync(output), {filter: e => { if (e.name.endsWith('.class')) classes++; return false; }});
    report.validation.classes = classes;
    report.gameRuntimeVerified = false;
    report.incrementalSourceBuild = {baseVersion: base, baseSha256: expected.sha256, modules: inputs,
        replacedClassEntries: 1, otherCompiledComponentsPreserved: true, noJumpDelay: 'always-on-local-player'};
    writeJson(output.replace(/\.jar$/, '.report.json'), report);
    console.log(`${target.minecraft}: packaged always-on local jump cooldown removal`);
}
