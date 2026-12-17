import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import {execFileSync, spawn} from 'node:child_process';
import {once} from 'node:events';
import {zipSync, strToU8} from 'fflate';
import {ROOT, readJson, writeJson, javaHome, sha256} from './common.mjs';
import {normalizeRuntimeArguments} from './runtime-classpath.mjs';
import {muteTestInstance} from './runtime-test-options.mjs';

const fwmPath = process.env.BADLION_FWM_TEST_JAR;
const reports = path.join(ROOT, fwmPath ? 'build/fwm-26.2' : 'build/stability-57');
const baseline = process.argv.includes('--baseline');
const rows = baseline ? readJson(path.join(ROOT, '../docs/titans-port/artifacts-latest.json')).versions
                      : readJson(path.join(ROOT, 'build/stability-57/artifacts.json'));
const modMenuPath = process.env.BADLION_TEST_MODMENU_JAR;
const overlayFix = process.env.BADLION_TEST_OVERLAY_FIX_JAR;
const probe = fwmPath ? 'FwmMenuProbe' : 'OverlayProbe';
const versions = process.argv.slice(2).filter(v => !v.startsWith('--'));
const python = path.join(process.env.LOCALAPPDATA, 'Programs/Python/Python312/python.exe');
const archive = process.env.BADLION_TEST_WORLDS || 'D:/OneLauncher-Aufbewahrung/20261204-194515/Testwelten-und-Nachweise.zip';
const java = javaHome();
const copyWorld = `import sys,zipfile,shutil
from pathlib import Path
target=Path(sys.argv[1]).resolve();mc=sys.argv[2]
assert 'runtime-tests' in target.parts and 'runs' in target.parts and not target.exists()
with zipfile.ZipFile(sys.argv[3]) as z:
    level=next(n for n in z.namelist() if '/runtime-tests/'+mc+'/runs/tab-performance-0.1.15-' in n and n.endswith('/saves/Cosmetics Test/level.dat'))
    prefix=level[:-len('level.dat')]
    for entry in z.infolist():
        if not entry.filename.startswith(prefix) or entry.is_dir():continue
        dest=(target/entry.filename[len(prefix):]).resolve()
        assert dest.is_relative_to(target)
        dest.parent.mkdir(parents=True,exist_ok=True)
        with z.open(entry) as src, dest.open('xb') as dst:shutil.copyfileobj(src,dst)`;

async function check(mc) {
    if (fwmPath && mc !== '26.2') throw Error('This FWM build targets 26.2');
    const candidate = rows.find(row => row.minecraft === mc);
    if (!candidate) throw Error('Missing build for ' + mc);
    const launch = readJson(path.join(ROOT, 'build/runtime-tests', mc, 'launch.json'));
    const runs = path.join(ROOT, 'build/runtime-tests', mc, 'runs');
    fs.mkdirSync(runs, {recursive:true});
    const run = fs.mkdtempSync(path.join(runs, (fwmPath ? 'fwm-menu-' : 'stability-') + Date.now() + '-'));
    const mods = path.join(run, 'mods');
    const installedInputs = fwmPath && process.env.BADLION_FWM_TEST_MODS;
    const inputs = installedInputs || path.join(ROOT, '.cache/runtime-test-inputs', mc, 'mods');
    fs.mkdirSync(mods, {recursive:true});
    for (const name of fs.readdirSync(inputs).filter(n => n.endsWith('.jar') && !/^(?:oneclient-unified|badlion-client)|probe\.jar$/i.test(n))) {
        if (fwmPath && /^(?:fwm-|modmenu-)/i.test(name)) continue;
        fs.copyFileSync(path.join(inputs, name), path.join(mods, name));
    }
    if (fwmPath) {
        fs.copyFileSync(fwmPath, path.join(mods, 'fwm-test.jar'));
        if (modMenuPath) fs.copyFileSync(modMenuPath, path.join(mods, 'modmenu-test.jar'));
    }
    if (overlayFix) fs.copyFileSync(overlayFix, path.join(mods, path.basename(overlayFix)));
    const client = path.join(mods, 'badlion-client.jar');
    fs.copyFileSync(candidate.artifact, client, fs.constants.COPYFILE_EXCL);
    if (sha256(fs.readFileSync(client)) !== candidate.sha256) throw Error('Client hash mismatch for ' + mc);
    fs.writeFileSync(path.join(run, 'options.txt'), 'maxFps:45\nrenderDistance:4\nsimulationDistance:5\n');
    muteTestInstance(run);
    writeJson(path.join(run, 'config/polyplus.json'), {onboardingCompleted:true, onboardingFeaturesApplied:true,
        onboardingSprintApplied:true, onboardingPolyBlurApplied:true, onboardingModSettingsVersion:100, acceptedLegalTerms:false});
    if (fwmPath) writeJson(path.join(run, 'config/polyplus-mainmenu.json'), {useVanillaMainMenu:true});
    writeJson(path.join(run, 'config/oneconfig.json'), {showFirstLaunchMessage:false, enableUISounds:false,
        enableUIMenuSounds:false, uiSoundVolume:0, uiAmbienceVolume:0, clientFont:0});
    writeJson(path.join(run, 'polyplus/privacy.json'), {state:'declined', terms_version:0, privacy_version:0, recorded_at:Date.now()});
    const world = path.join(run, 'saves/Cosmetics Test');
    execFileSync(python, ['-c', copyWorld, world, mc, archive], {windowsHide:true});
    if (mc.startsWith('26.')) execFileSync(python, [path.join(ROOT, 'build/inspection/prepare-test-level.py'),
        path.join(world, 'level.dat'), path.join(ROOT, '.cache/game/versions', mc + '.jar'), mc], {windowsHide:true});
    const args = normalizeRuntimeArguments(launch.args);
    const classes = path.join(run, 'probe-classes');
    fs.mkdirSync(classes);
    execFileSync(path.join(java,'bin/javac.exe'), ['--release','17','-proc:none','-cp',args[args.indexOf('-cp')+1],'-d',classes,
        path.join(ROOT,'test/fixtures/cosmetics-scrollbar/ScrollbarProbe.java'),
        path.join(ROOT,`test/fixtures/stability/${probe}.java`)], {windowsHide:true,stdio:'inherit'});
    fs.writeFileSync(path.join(mods,'overlay-probe.jar'), zipSync({
        'fabric.mod.json':strToU8(JSON.stringify({schemaVersion:1,id:'badlion_overlay_probe',version:'1.0.0',environment:'client',
            entrypoints:{client:[`badlion.test.${probe}`]}})),
        [`badlion/test/${probe}.class`]:fs.readFileSync(path.join(classes,`badlion/test/${probe}.class`)),
        'badlion/test/ScrollbarProbe.class':fs.readFileSync(path.join(classes,'badlion/test/ScrollbarProbe.class'))
    }));
    for (const [flag,value] of [['--gameDir',run],['--accessToken','0'],['--username','OverlayTest'],
        ['--uuid','70ab876405754cfab73f388e5648c735'],['--width','960'],['--height','540']]) {
        if (!args.includes(flag)) throw Error('Missing launch option ' + flag);
        args[args.indexOf(flag)+1] = value;
    }
    const native = args.findIndex(a => a.startsWith('-Dorg.lwjgl.system.SharedLibraryExtractPath='));
    if (native >= 0) {
        fs.mkdirSync(path.join(run,'native-runtime'));
        args[native] = '-Dorg.lwjgl.system.SharedLibraryExtractPath=' + path.join(run,'native-runtime');
    }
    const home = path.join(run, 'home');
    fs.mkdirSync(home);
    args.unshift('-Dbadlion.test.mc=' + mc, '-Dbadlion.test.baseline=' + baseline, '-Duser.home=' + home);
    if (!fwmPath && !['1.8.9','1.21.1'].includes(mc)) args.push('--quickPlaySingleplayer','Cosmetics Test');
    const log = path.join(run, 'process.log');
    console.log(mc, 'running', log);
    const child = spawn(path.join(java,'bin/java.exe'), args, {cwd:run, windowsHide:true, stdio:['ignore','pipe','pipe'],
        env: {...process.env, APPDATA:home, LOCALAPPDATA:home, USERPROFILE:home}});
    const close = once(child, 'close');
    if (child.pid) {
        try { os.setPriority(child.pid, os.constants.priority.PRIORITY_BELOW_NORMAL); }
        catch { /* Optional, the render limit still applies. */ }
    }
    let text = '';
    for (const stream of [child.stdout,child.stderr]) stream.on('data',chunk => {
        text += chunk.toString();
        fs.appendFileSync(log,chunk);
    });
    const start = Date.now();
    while (child.exitCode === null && child.signalCode === null && Date.now()-start < 210000) {
        if (/BADLION_(?:OVERLAY|FWM)_(?:PASS|FAIL)|Game crashed!|Incompatible mods found|NoSuchFieldError: .*enableBackgroundBlur/.test(text)) break;
        await new Promise(resolve => setTimeout(resolve, 500));
    }
    if (child.exitCode === null && child.signalCode === null) child.kill();
    await close;
    if (fwmPath) {
        const passed = text.includes('BADLION_FWM_PASS');
        const result = {minecraft:mc, artifact:candidate.artifact, sha256:candidate.sha256,
            passed, fullModList:Boolean(installedInputs), modMenu:Boolean(modMenuPath),
            overlayFixSha256:overlayFix ? sha256(fs.readFileSync(overlayFix)) : null,
            fwmSha256:sha256(fs.readFileSync(fwmPath)), log,
            modsRendered:text.includes('BADLION_FWM_MODS_RENDERED'),
            fwmSettingsRendered:text.includes('BADLION_FWM_SETTINGS_RENDERED'),
            accountMenuOpened:text.includes('BADLION_FWM_OPEN_ACCOUNT'),
            reproducedBlurCrash:/NoSuchFieldError: .*enableBackgroundBlur/.test(text)};
        writeJson(path.join(reports, path.basename(run) + '.json'),result);
        fs.unlinkSync(client);
        fs.unlinkSync(path.join(mods, 'fwm-test.jar'));
        console.log(mc, passed ? 'FWM PASS' : 'FWM FAIL');
        if (!passed) process.exitCode = 1;
        return;
    }
    const menus = Array.from(text.matchAll(/BADLION_OVERLAY_OK (\w+)/g), m => m[1]);
    const errors = [...new Set(text.match(/BADLION_OVERLAY_FAIL|Game crashed!|Incompatible mods found|Mixin apply .*failed|ExceptionInInitializerError|NoSuch(?:Field|Method)Error|AbstractMethodError|Failed to load chat delegations|Could not write shader cache file/g))];
    const offline = text.includes('BADLION_OFFLINE_CHECKS_PASS');
    const passed = text.includes('BADLION_OVERLAY_PASS') && menus.length === 2 && offline && !errors.length;
    const result = {minecraft:mc, baseline, sha256:candidate.sha256, passed, menus, errors, offline,
        worldLoaded:text.includes('BADLION_OVERLAY_WORLD_READY'), reproduced:/NoSuchFieldError: .*enableBackgroundBlur/.test(text),
        isolated:true, audioMuted:true, authenticated:false, log, durationMs:Date.now()-start};
    writeJson(path.join(reports, (baseline ? 'baseline-' : 'test-') + mc + '.json'),result);
    // Keep the receipt, world and logs. The verified source JAR is already retained separately.
    fs.unlinkSync(client);
    console.log(mc, passed ? 'PASS' : result.reproduced ? 'REPRODUCED' : 'FAIL', menus, errors);
    if (!(baseline ? result.reproduced : passed)) process.exitCode = 1;
}

for (const mc of versions.length ? versions : fwmPath ? ['26.2'] : readJson(path.join(ROOT,'config/versions.json')).map(row => row.minecraft)) {
    await check(mc);
}
