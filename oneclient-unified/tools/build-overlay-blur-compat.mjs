import fs from 'node:fs';
import path from 'node:path';
import {execFileSync} from 'node:child_process';
import {zipSync, strToU8} from 'fflate';
import {ROOT, javaHome, readJson, sha256, writeJson} from './common.mjs';
import {normalizeRuntimeArguments} from './runtime-classpath.mjs';

const published = readJson(path.join(ROOT, '../docs/titans-port/artifacts-latest.json'));
if (published.buildVersion !== '0.1.56') throw Error('This add-on targets published 0.1.56 on Minecraft 26.2');
const baseline = published.versions.find(row => row.minecraft === '26.2');
if (!baseline || sha256(fs.readFileSync(baseline.artifact)) !== baseline.sha256) throw Error('Baseline integrity check failed');

const settings = readJson(path.join(ROOT, 'build/runtime-tests/26.2/launch.json'));
const args = normalizeRuntimeArguments(settings.args);
const classpath = [args[args.indexOf('-cp') + 1], baseline.artifact].join(path.delimiter);
const output = path.join(ROOT, 'build/fwm-26.2/overlay-blur-compat');
const classes = path.join(output, 'classes');
fs.mkdirSync(classes, {recursive:true});
const source = path.join(ROOT, 'patches/overlay-blur-compat');
const names = ['PublishedClientOnly', 'OverlayBlurMixin'];
execFileSync(path.join(javaHome(), 'bin/javac.exe'),
    ['--release','17','-proc:none','-cp',classpath,'-d',classes,...names.map(name => path.join(source,name + '.java'))],
    {windowsHide:true,stdio:'inherit'});

const id = 'badlion_overlay_blur_compat';
const version = '1.0.0';
const pkg = 'org.badlion.compat.overlayblur';
const mixinFile = 'badlion-overlay-blur-compat.mixins.json';
const manifest = {
    schemaVersion:1, id, version, name:'Badlion Menu Blur Fix',
    description:'Fixes the menu blur setting lookup in Badlion 0.1.56 on Minecraft 26.2.',
    environment:'client', mixins:[mixinFile], depends:{minecraft:'26.2',fabricloader:'>=0.18.4'}
};
const entries = {
    'fabric.mod.json':strToU8(JSON.stringify(manifest)),
    [mixinFile]:strToU8(JSON.stringify({
        required:true, package:pkg, plugin:pkg + '.PublishedClientOnly',
        compatibilityLevel:'JAVA_17', client:['OverlayBlurMixin']
    }))
};
const packagePath = pkg.replaceAll('.', '/');
for (const name of names) {
    const entry = packagePath + '/' + name + '.class';
    entries[entry] = fs.readFileSync(path.join(classes, entry));
}
const jar = path.join(output, 'badlion-menu-blur-fix-26.2-1.0.0.jar');
const bytes = zipSync(entries, {mtime:new Date(2026, 0, 1)});
fs.writeFileSync(jar, bytes);
writeJson(path.join(output, 'artifact.json'), {jar, sha256:sha256(bytes), baselineSha256:baseline.sha256});
console.log(jar);
