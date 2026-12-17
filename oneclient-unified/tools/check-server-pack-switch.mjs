import fs from 'node:fs';
import path from 'node:path';
import os from 'node:os';
import {execFileSync, spawn} from 'node:child_process';
import {once} from 'node:events';
import {zipSync, strToU8} from 'fflate';
import {ROOT, javaHome, readJson, sha256, writeJson} from './common.mjs';
import {normalizeRuntimeArguments} from './runtime-classpath.mjs';
import {muteTestInstance} from './runtime-test-options.mjs';

const mc = '26.2';
const baseline = process.argv.includes('--without-fix');
const recovery = process.env.BADLION_TEXTURE_RECOVERY;
const release = readJson(path.join(ROOT, '../docs/titans-port/artifacts-latest.json'));
const client = release.versions.find(record => record.minecraft === mc);
const fix = readJson(path.join(ROOT, 'build/server-pack-font-compat/artifact.json'));
const args = normalizeRuntimeArguments(readJson(path.join(ROOT, 'build/runtime-tests', mc, 'launch.json')).args);
const runs = path.join(ROOT, 'build/runtime-tests', mc, 'runs');
fs.mkdirSync(runs, {recursive:true});
const run = fs.mkdtempSync(path.join(runs, 'server-pack-switch-'));
const mods = path.join(run, 'mods');
const testHome = path.join(run, 'home');
const classes = path.join(run, 'classes');
for (const directory of [mods, testHome, classes]) fs.mkdirSync(directory);

function copyVerified(source, destination, expected) {
    fs.copyFileSync(source, destination, fs.constants.COPYFILE_EXCL);
    if (expected && sha256(fs.readFileSync(destination)) !== expected) throw Error('Fixture hash changed: ' + path.basename(source));
}
const downloads = path.join(process.env.APPDATA, 'Badlion Client/Badlion/.minecraft/downloads');
const packInputs = [
    ['8d22ea63-51b0-3884-9b28-7f4f772e9174','675378240e04a3867feade82ede91d10ab975d31'],
    ['06aec881-68bf-3d00-890c-7428cfe48b8c','2c8a2b6622b04615e4c6e5fdba94df79c52f6d34']
];
const packPaths = packInputs.map(([id, name], i) => {
    const destination = path.join(run, `pack-${i}.zip`);
    copyVerified(path.join(downloads, id, name), destination);
    return destination;
});
const inputs = path.join(ROOT, '.cache/runtime-test-inputs', mc, 'mods');
for (const name of fs.readdirSync(inputs).filter(n => n.endsWith('.jar'))) copyVerified(path.join(inputs,name),path.join(mods,name));
const clientCopy = path.join(mods, 'badlion-client.jar');
copyVerified(client.artifact,clientCopy,client.sha256);
if (!baseline) copyVerified(fix.jar,path.join(mods,path.basename(fix.jar)),fix.sha256);
const jdk = javaHome();
execFileSync(path.join(jdk, 'bin/javac.exe'),
    ['--release','25','-proc:none','-cp',args[args.indexOf('-cp')+1],'-d',classes,
     path.join(ROOT, 'test/fixtures/stability/ServerPackSwitchProbe.java')], {windowsHide:true,stdio:'inherit'});
const classPath = 'badlion/test/ServerPackSwitchProbe.class';
fs.writeFileSync(path.join(mods,'server-pack-probe.jar'),zipSync({
    'fabric.mod.json':strToU8(JSON.stringify({schemaVersion:1,id:'server_pack_switch_probe',version:'1.0.0',
        environment:'client',entrypoints:{client:['badlion.test.ServerPackSwitchProbe']}})),
    [classPath]:fs.readFileSync(path.join(classes,classPath))
}));
let options = 'maxFps:30\nrenderDistance:2\n';
if (recovery) {
    const packDirectory = path.join(run, 'resourcepacks');
    fs.mkdirSync(packDirectory);
    copyVerified(recovery, path.join(packDirectory, 'texture-recovery.zip'));
    options += 'resourcePacks:["vanilla","file/texture-recovery.zip"]\n';
}
fs.writeFileSync(path.join(run,'options.txt'),options);
muteTestInstance(run);
writeJson(path.join(run,'config/polyplus-mainmenu.json'),{useVanillaMainMenu:true});
writeJson(path.join(run,'config/oneconfig.json'),{showFirstLaunchMessage:false,enableUISounds:false,enableUIMenuSounds:false});
writeJson(path.join(run,'polyplus/privacy.json'),{state:'declined', terms_version:0, privacy_version:0, recorded_at:Date.now()});
for (const [flag,value] of [['--gameDir',run],['--accessToken','0'],['--username','PackProbe'],
    ['--uuid','70ab876405754cfab73f388e5648c735'],['--width','840'],['--height','480']]) {
    if (!args.includes(flag)) throw Error('Missing launch option ' + flag);
    args[args.indexOf(flag)+1] = value;
}
const native = args.findIndex(a => a.startsWith('-Dorg.lwjgl.system.SharedLibraryExtractPath='));
if (native >= 0) args[native] = '-Dorg.lwjgl.system.SharedLibraryExtractPath=' + path.join(run,'native-runtime');
args.unshift('-Duser.home='+testHome,'-Dbadlion.test.pack.first='+packPaths[0],'-Dbadlion.test.pack.second='+packPaths[1]);
if (recovery || process.argv.includes('--expect-missing-textures')) {
    args.unshift('-Dbadlion.test.textureRecovery=' + Boolean(recovery));
}
const log = path.join(run,'process.log');
const child = spawn(path.join(jdk,'bin/java.exe'),args,{cwd:run,windowsHide:true,stdio:['ignore','pipe','pipe'],
    env:{...process.env, APPDATA:testHome, LOCALAPPDATA:testHome, USERPROFILE:testHome}});
const closed = once(child,'close');
if (child.pid) {
    try { os.setPriority(child.pid, os.constants.priority.PRIORITY_BELOW_NORMAL); } catch {}
}
console.log(log);
let tail = '', pass = false, first = false, fail = false, rollback = false;
for (const stream of [child.stdout,child.stderr]) stream.on('data', chunk => {
    fs.appendFileSync(log,chunk);
    tail = (tail.slice(-1000) + chunk.toString());
    pass ||= tail.includes('BADLION_SERVER_PACK_PASS');
    first ||= tail.includes('BADLION_SERVER_PACK_FIRST_APPLIED');
    rollback ||= tail.includes('Default font failed to load');
    fail ||= /BADLION_SERVER_PACK_FAIL|Incompatible mods found|Game crashed!/.test(tail);
});
try {
    const deadline = Date.now()+150000;
    while (child.exitCode === null && child.signalCode === null && Date.now()<deadline && !pass && !fail && !(baseline && rollback)) {
        await new Promise(resolve => setTimeout(resolve,300));
    }
} finally {
    if (child.exitCode === null && child.signalCode === null) child.kill();
    await closed;
    fs.unlinkSync(clientCopy);
    for (const pack of packPaths) fs.unlinkSync(pack);
}
const passed = first && pass && !fail && !rollback;
const reproduced = first && rollback;
const result = {minecraft:mc,baseline,passed,reproduced,clientSha256:client.sha256,fixSha256:baseline?null:fix.sha256,log};
const receipt = recovery ? 'texture-recovery.json' : process.argv.includes('--expect-missing-textures')
    ? 'texture-baseline.json' : baseline ? 'baseline.json' : 'verified.json';
if (recovery) result.recoverySha256 = sha256(fs.readFileSync(recovery));
writeJson(path.join(ROOT,'build/server-pack-font-compat',receipt),result);
console.log(JSON.stringify(result));
if (!(baseline?reproduced:passed)) process.exitCode = 1;
