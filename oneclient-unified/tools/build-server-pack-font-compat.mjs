import fs from 'node:fs';
import path from 'node:path';
import {execFileSync} from 'node:child_process';
import {zipSync, strToU8} from 'fflate';
import {ROOT, javaHome, readJson, sha256, writeJson} from './common.mjs';
import {normalizeRuntimeArguments} from './runtime-classpath.mjs';

const mc = '26.2';
const launch = readJson(path.join(ROOT, 'build/runtime-tests', mc, 'launch.json'));
const args = normalizeRuntimeArguments(launch.args);
const classpath = args[args.indexOf('-cp') + 1];
const output = path.join(ROOT, 'build/server-pack-font-compat');
const classes = path.join(output, 'classes');
fs.mkdirSync(classes, {recursive:true});
const source = path.join(ROOT, 'patches/server-pack-font-compat/SkipFailedGlyphProvider.java');
execFileSync(path.join(javaHome(), 'bin/javac.exe'),
    ['--release','17','-proc:none','-cp',classpath,'-d',classes,source], {windowsHide:true,stdio:'inherit'});

const name = 'badlion-server-pack-font-fix';
const pkg = 'org.badlion.compat.serverpack';
const mixinFile = name + '.mixins.json';
const classPath = pkg.replaceAll('.', '/') + '/SkipFailedGlyphProvider.class';
const jar = path.join(output, name + '-26.2-1.0.0.jar');
const data = zipSync({
    'fabric.mod.json':strToU8(JSON.stringify({
        schemaVersion:1, id:'badlion_server_pack_font_fix', version:'1.0.0', name:'Badlion Server Pack Font Fix',
        environment:'client', mixins:[mixinFile], depends:{minecraft:mc, fabricloader:'>=0.18.4', oneclient_unified:'*'}
    })),
    [mixinFile]:strToU8(JSON.stringify({
        required:true, package:pkg, compatibilityLevel:'JAVA_17',
        client:['SkipFailedGlyphProvider'], injectors:{defaultRequire:1}
    })),
    [classPath]:fs.readFileSync(path.join(classes,classPath))
}, {mtime:new Date(2026,0,1)});
fs.writeFileSync(jar,data);
writeJson(path.join(output,'artifact.json'),{minecraft:mc, jar, sha256:sha256(data)});
console.log(jar);
