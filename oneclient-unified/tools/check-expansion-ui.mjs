import fs from 'node:fs';
import path from 'node:path';
import {execFileSync,spawn} from 'node:child_process';
import {zipSync,strToU8} from 'fflate';
import {ROOT,readJson,writeJson,javaHome,sha256} from './common.mjs';
import {normalizeRuntimeArguments} from './runtime-classpath.mjs';
import {muteTestInstance} from './runtime-test-options.mjs';

const mc=process.argv[2]??'26.2';
if(mc!=='26.2')throw Error('This native pointer fixture targets the 26.2 input API.');
const reportDirectory=path.join(ROOT,process.argv.includes('--release')?'build/expansion60-release':'build/expansion60');
const candidate=readJson(path.join(reportDirectory,'artifacts.json')).find(r=>r.minecraft===mc);
const launch=readJson(path.join(ROOT,`build/runtime-tests/${mc}/launch.json`));
const run=path.join(ROOT,`build/runtime-tests/${mc}/runs/expansion60-ui-${Date.now()}`);
const mods=path.join(run,'mods');fs.mkdirSync(mods,{recursive:true});
const baseline=readJson(path.join(ROOT,`build/logs/cosmetic-qa-${mc}-0.1.14.json`));
for(const name of fs.readdirSync(path.join(baseline.runDirectory,'mods')).filter(n=>n.endsWith('.jar')))
    fs.copyFileSync(path.join(baseline.runDirectory,'mods',name),path.join(mods,name));
fs.copyFileSync(candidate.artifact,path.join(mods,'badlion-client.jar'));
muteTestInstance(run);
writeJson(path.join(run,'config/polyplus.json'),{onboardingCompleted:true,onboardingFeaturesApplied:true,onboardingSprintApplied:true,onboardingPolyBlurApplied:true,onboardingModSettingsVersion:100,acceptedLegalTerms:false});
writeJson(path.join(run,'config/oneconfig.json'),{showFirstLaunchMessage:false,enableUISounds:false,enableUIMenuSounds:false,uiSoundVolume:0,uiAmbienceVolume:0,clientFont:0});
writeJson(path.join(run,'polyplus/privacy.json'),{state:'declined',terms_version:0,privacy_version:0,recorded_at:Date.now()});
const python=path.join(process.env.LOCALAPPDATA,'Programs/Python/Python312/python.exe');
const world=path.join(run,'saves/Cosmetics Test');
execFileSync(python,['-c',`import sys,zipfile
from pathlib import Path
target=Path(sys.argv[1]);assert 'runtime-tests' in target.parts and 'runs' in target.parts
with zipfile.ZipFile('D:/OneLauncher-Aufbewahrung/20261204-194515/Testwelten-und-Nachweise.zip') as archive:
    level=next(n for n in archive.namelist() if '/runtime-tests/26.2/runs/tab-performance-0.1.15-' in n and n.endswith('/saves/Cosmetics Test/level.dat'))
    prefix=level[:-len('level.dat')]
    for info in archive.infolist():
        if not info.filename.startswith(prefix):continue
        relative=Path(info.filename[len(prefix):]);assert '..' not in relative.parts and not relative.is_absolute()
        dest=target/relative;dest.parent.mkdir(parents=True,exist_ok=True);dest.write_bytes(archive.read(info))
`,world],{windowsHide:true,stdio:'pipe'});
execFileSync(python,[path.join(ROOT,'build/inspection/prepare-test-level.py'),path.join(world,'level.dat'),path.join(ROOT,'.cache/game/versions',mc+'.jar'),mc],{windowsHide:true,stdio:'pipe'});
const classes=path.join(ROOT,'build/expansion60/probe-classes');fs.mkdirSync(classes,{recursive:true});
execFileSync(path.join(javaHome(),'bin/javac.exe'),['--release','17','-proc:none','-cp',launch.args[launch.args.indexOf('-cp')+1],'-d',classes,path.join(ROOT,'test/fixtures/cosmetics-scrollbar/ScrollbarProbe.java'),...['ExpansionUiProbe','FrameKeyboardMixin','FrameMouseMixin'].map(name=>path.join(ROOT,'test/fixtures/expansion60',name+'.java'))],{windowsHide:true,stdio:'inherit'});
fs.writeFileSync(path.join(mods,'scrollbar-probe.jar'),zipSync({
    'fabric.mod.json':strToU8(JSON.stringify({schemaVersion:1,id:'cosmetics_scrollbar_probe',version:'1.0.0',environment:'client',entrypoints:{client:['badlion.test.ExpansionUiProbe']},mixins:['badlion-ui-probe.mixins.json']})),
    'badlion-ui-probe.mixins.json':strToU8(JSON.stringify({required:true,package:'badlion.test.mixin',compatibilityLevel:'JAVA_17',client:['FrameKeyboardMixin','FrameMouseMixin'],injectors:{defaultRequire:1}})),
    'badlion/test/mixin/FrameKeyboardMixin.class':fs.readFileSync(path.join(classes,'badlion/test/mixin/FrameKeyboardMixin.class')),
    'badlion/test/mixin/FrameMouseMixin.class':fs.readFileSync(path.join(classes,'badlion/test/mixin/FrameMouseMixin.class')),
    'badlion/test/ExpansionUiProbe.class':fs.readFileSync(path.join(classes,'badlion/test/ExpansionUiProbe.class')),
    'badlion/test/ScrollbarProbe.class':fs.readFileSync(path.join(classes,'badlion/test/ScrollbarProbe.class')),
}));
const args=normalizeRuntimeArguments(launch.args);args[args.indexOf('--gameDir')+1]=run;
for(const [flag,value]of [['--width','1280'],['--height','720']])args[args.indexOf(flag)+1]=value;
const native=args.findIndex(a=>a.startsWith('-Dorg.lwjgl.system.SharedLibraryExtractPath='));
if(native>=0)args[native]='-Dorg.lwjgl.system.SharedLibraryExtractPath='+path.join(run,'native-runtime');
args.push('--quickPlaySingleplayer','Cosmetics Test');
const log=path.join(run,'process.log');fs.writeFileSync(log,'');
const child=spawn(path.join(javaHome(),'bin/java.exe'),args,{cwd:run,windowsHide:true,stdio:['ignore','pipe','pipe']});
let text='',closed=false;for(const stream of [child.stdout,child.stderr])stream.on('data',chunk=>{text+=chunk.toString();fs.appendFileSync(log,chunk);});
child.once('close',()=>closed=true);child.once('error',error=>{text+='\n'+error;closed=true;});
const start=Date.now();while(!closed&&Date.now()-start<300000){
    if(/BADLION_EXPANSION_UI_(?:PASS|FAIL)|Game crashed!|Incompatible mods found/.test(text))break;
    await new Promise(resolve=>setTimeout(resolve,500));
}
if(!closed)child.kill();await new Promise(resolve=>{if(closed)resolve();else child.once('close',resolve);});
const errors=text.split(/\r?\n/).filter(l=>/BADLION_EXPANSION_UI_FAIL|Game crashed!|Incompatible mods found|Mixin apply.*failed|ExceptionInInitializerError/.test(l));
const screenshots=fs.existsSync(path.join(run,'screenshots'))?fs.readdirSync(path.join(run,'screenshots')).filter(n=>n.endsWith('.png')).map(n=>path.join(run,'screenshots',n)):[];
const result={minecraft:mc,artifact:candidate.artifact,sha256:sha256(fs.readFileSync(candidate.artifact)),passed:text.includes('BADLION_EXPANSION_UI_PASS')&&errors.length===0&&screenshots.length>=7,isolated:true,audioMuted:true,authenticated:false,errors,screenshots,runDirectory:run,log};
writeJson(path.join(reportDirectory,'native-validation.json'),result);console.log(JSON.stringify(result));if(!result.passed)process.exitCode=1;
