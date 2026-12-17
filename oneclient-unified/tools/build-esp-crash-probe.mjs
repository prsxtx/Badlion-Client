import fs from 'node:fs';
import path from 'node:path';
import {execFileSync} from 'node:child_process';
import {unzipSync,zipSync,strToU8} from 'fflate';
import {ROOT,readJson,javaHome} from './common.mjs';

const work=path.join(ROOT,'build/esp-crash');
const classes=path.join(work,'probe-classes');fs.mkdirSync(classes,{recursive:true});
const launch=readJson(path.join(ROOT,'build/runtime-tests/1.8.9/launch.json'));
const base=path.join(ROOT,'build/admin-tools-port/probe.jar');
const lwjgl=path.join(process.env.APPDATA,'Badlion Client/Badlion/metadata/libraries/org/lwjgl');
const client=readJson(path.join(ROOT,'../docs/titans-port/artifacts-latest.json')).versions.find(row=>row.minecraft==='1.8.9').artifact;
const cp=[launch.args[launch.args.indexOf('-cp')+1],base,client,
    path.join(lwjgl,'lwjgl-opengl/3.4.3/lwjgl-opengl-3.4.3.jar'),path.join(lwjgl,'lwjgl/3.4.3/lwjgl-3.4.3.jar')].join(path.delimiter);
const fixture=path.join(ROOT,'test/fixtures/esp-render-state');
const generated=path.join(work,'TabPerformanceProbe.java');
const generatedSource=fs.readFileSync(path.join(ROOT,'build/admin-tools-port/TabPerformanceProbe.java'),'utf8');
fs.writeFileSync(generated,generatedSource.replace('if(worldTicks>=70&&(worldTicks-70)%36==30)screenshot();',
    'if(worldTicks>=70&&(worldTicks-70)%(Boolean.getBoolean("badlion.test.visualPerformance")?Integer.getInteger("badlion.test.visualStep",120):36)==(Boolean.getBoolean("badlion.test.visualPerformance")?Integer.getInteger("badlion.test.visualStep",120)-7:30))screenshot();'));
execFileSync(path.join(javaHome(),'bin/javac.exe'),['--release','17','-proc:none','-cp',cp,'-d',classes,
    path.join(fixture,'VisualStateGuard.java'),path.join(fixture,'VisualModelStateMixin.java'),path.join(fixture,'VisualPostStateMixin.java'),
    path.join(fixture,'VisualBenchmark.java'),path.join(fixture,'VisualBenchmarkMixin.java'),
    path.join(ROOT,'build/inspection/AdminVisualProbe.java'),path.join(ROOT,'build/inspection/MovementProbe.java'),
    path.join(ROOT,'build/inspection/AdminMenuProbe.java'),path.join(ROOT,'build/inspection/JumpDelayProbe.java'),
    path.join(ROOT,'build/inspection/AdminToolsProbe.java'),path.join(ROOT,'build/inspection/CapeEquipUiProbe.java'),path.join(ROOT,'build/inspection/ResourcePackSearchProbe.java'),path.join(ROOT,'build/inspection/ZoomProbe.java'),generated],{windowsHide:true,stdio:'inherit'});
const archive=unzipSync(fs.readFileSync(base));
for(const name of ['badlion/test/guard/VisualStateGuard.class','badlion/test/esp/VisualModelStateMixin.class','badlion/test/esp/VisualPostStateMixin.class','badlion/test/guard/VisualBenchmark.class','badlion/test/esp/VisualBenchmarkMixin.class','badlion/test/AdminVisualProbe.class','badlion/test/TabPerformanceProbe.class','badlion/test/MovementProbe.class','badlion/test/AdminMenuProbe.class','badlion/test/JumpDelayProbe.class','badlion/test/AdminToolsProbe.class'])
    archive[name]=fs.readFileSync(path.join(classes,name));
const meta=JSON.parse(Buffer.from(archive['fabric.mod.json']).toString());
archive['badlion/test/CapeEquipUiProbe.class']=fs.readFileSync(path.join(classes,'badlion/test/CapeEquipUiProbe.class'));
archive['badlion/test/ResourcePackSearchProbe.class']=fs.readFileSync(path.join(classes,'badlion/test/ResourcePackSearchProbe.class'));
archive['badlion/test/ZoomProbe.class']=fs.readFileSync(path.join(classes,'badlion/test/ZoomProbe.class'));
meta.mixins=[...(meta.mixins??[]),'esp-state-regression.mixins.json'];
archive['fabric.mod.json']=strToU8(JSON.stringify(meta));
archive['esp-state-regression.mixins.json']=strToU8(JSON.stringify({required:true,package:'badlion.test.esp',
    compatibilityLevel:'JAVA_17',client:['VisualModelStateMixin','VisualPostStateMixin'],injectors:{defaultRequire:1}}));
fs.writeFileSync(path.join(work,'probe.jar'),zipSync(archive));
archive['esp-state-regression.mixins.json']=strToU8(JSON.stringify({required:true,package:'badlion.test.esp',
    compatibilityLevel:'JAVA_17',client:['VisualBenchmarkMixin'],injectors:{defaultRequire:1}}));
fs.writeFileSync(path.join(work,'benchmark-probe.jar'),zipSync(archive));
console.log('Built ESP state guard and crowded offline avatar regression fixture.');
