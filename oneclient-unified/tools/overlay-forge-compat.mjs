import fs from 'node:fs';
import path from 'node:path';
import {execFileSync} from 'node:child_process';
import {unzipSync} from 'fflate';
import {ROOT, readJson, writeJson, sha256} from './common.mjs';

const [base, version, minecraft] = process.argv.slice(2);
if (![base, version].every(v => /^0\.1\.\d+$/.test(v)) || base === version) throw Error('Expected base and new client version');
const release = readJson(path.join(ROOT, `../docs/titans-port/client-${base}-release.json`));
const source = readJson(path.join(ROOT, 'build/source-builds-ForgeCompat-1.8.9.json'))[0];
if (source.status !== 'built') throw Error('ForgeCompat build missing');
for (const target of readJson(path.join(ROOT, 'config/versions.json')).filter(v => !minecraft || v.minecraft === minecraft)) {
    const name = `Badlion-Client-${target.minecraft}-${target.loader}`;
    const input = path.join(ROOT, 'dist', `${name}-${base}.jar`);
    const expected = release.versions.find(v => v.minecraft === target.minecraft);
    if (sha256(fs.readFileSync(input)) !== expected.sha256) throw Error('Unverified base');
    const files = unzipSync(fs.readFileSync(input), {filter: e => e.name === 'fabric.mod.json'});
    const metadata = JSON.parse(Buffer.from(files['fabric.mod.json']).toString());
    metadata.version = metadata.version.replace(`unified.${base}.`, `unified.${version}.`);
    metadata.custom['oneclient-unified'].buildVersion = version;
    const replacement = {'fabric.mod.json': Buffer.from(JSON.stringify(metadata, null, 2) + '\n')};
    const inputs = [];
    if (target.minecraft === '1.8.9') {
        for (const artifact of source.artifacts['1.8.9']) {
            const bytes = fs.readFileSync(artifact);
            Object.assign(replacement, unzipSync(bytes, {filter: e => e.name.endsWith('.class') && (e.name.startsWith('org/polyfrost/forgecompat/') || ['net/minecraftforge/client/ForgeHooksClient.class','net/minecraftforge/client/event/FOVUpdateEvent.class'].includes(e.name))}));
            inputs.push({module: 'ForgeCompat', artifact, sha256: sha256(bytes)});
        }
        if (!replacement['org/polyfrost/forgecompat/AdminForgeMod.class']) throw Error('Admin gate missing');
    }
    const work = path.join(ROOT, 'build/forge-compat', version, target.minecraft);
    for (const [name, bytes] of Object.entries(replacement)) {
        const file = path.join(work, name); fs.mkdirSync(path.dirname(file), {recursive: true}); fs.writeFileSync(file, bytes);
    }
    const output = path.join(ROOT, 'dist', `${name}-${version}.jar`);
    fs.copyFileSync(input, output + '.building');
    execFileSync('C:/Program Files/7-Zip/7z.exe', ['a', '-tzip', '-mx=6', '-mmt=2', '-bso0', '-bsp0', output + '.building', ...Object.keys(replacement)], {cwd: work, windowsHide: true});
    fs.renameSync(output + '.building', output);
    const report = readJson(input.replace(/\.jar$/, '.report.json'));
    report.sha256 = report.validation.sha256 = sha256(fs.readFileSync(output));
    let classes = 0;
    unzipSync(fs.readFileSync(output), {filter: e => { if (e.name.endsWith('.class')) classes++; return false; }});
    report.validation.classes = classes;
    report.gameRuntimeVerified = false;
    report.incrementalSourceBuild = {baseVersion: base, baseSha256: expected.sha256, modules: inputs,
        replacedClassEntries: Object.keys(replacement).length - 1, otherCompiledComponentsPreserved: true};
    writeJson(output.replace(/\.jar$/, '.report.json'), report);
    console.log(`${target.minecraft}: packaged ${Object.keys(replacement).length - 1} bridge classes`);
}
