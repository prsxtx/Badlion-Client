import fs from 'node:fs';
import path from 'node:path';
import {execFileSync} from 'node:child_process';
import {unzipSync} from 'fflate';
import {ROOT,readJson,writeJson,sha256} from './common.mjs';
import {successfulBuilds} from './build-reports.mjs';

const [base,version]=process.argv.slice(2);
if(![base,version].every(v=>/^0\.1\.\d+$/.test(v))||base===version)throw Error('Distinct base/output versions required');
const receipt=readJson(path.join(ROOT,`../docs/titans-port/client-${base}-release.json`));
const wanted=name=>/^org\/polyfrost\/polysprint\/(?:client\/(?:LegacyMovement|EagleConfig|KeepSprintConfig|PolySprintClient)(?:\$[^/]*)?|mixins\/(?:Mixin_KeepSprint|Mixin_KeepSprintFov|event\/Mixin_SprintEvent))\.class$/.test(name)||name==='mixins.polysprint.json';
const compiled=successfulBuilds('1.8.9').get('PolySprint');
if(!compiled)throw Error('Missing 1.8.9 source build');
const fresh={},inputs=[];
for(const file of compiled.files){
 const bytes=fs.readFileSync(file);inputs.push({module:'PolySprint',artifact:file,sha256:sha256(bytes)});
 Object.assign(fresh,unzipSync(bytes,{filter:e=>wanted(e.name)}));
}
for(const name of ['LegacyMovement','EagleConfig','KeepSprintConfig'])if(!fresh[`org/polyfrost/polysprint/client/${name}.class`])throw Error('Missing '+name);
if(!fresh['mixins.polysprint.json'])throw Error('Missing legacy mixin registration');
for(const target of readJson(path.join(ROOT,'config/versions.json'))){
 if(process.argv.includes('--legacy-only')&&target.minecraft!=='1.8.9')continue;
 const old=path.join(ROOT,`dist/Badlion-Client-${target.minecraft}-${target.loader}-${base}.jar`);
 const before=fs.readFileSync(old),expected=receipt.versions.find(v=>v.minecraft===target.minecraft);
 if(sha256(before)!==expected.sha256)throw Error('Unverified baseline');
 const metadata=JSON.parse(Buffer.from(unzipSync(before,{filter:e=>e.name==='fabric.mod.json'})['fabric.mod.json']).toString());
 metadata.version=metadata.version.replace(`unified.${base}.`,`unified.${version}.`);
 metadata.custom['oneclient-unified'].buildVersion=version;
 const updated={...(target.minecraft==='1.8.9'?fresh:{}),'fabric.mod.json':Buffer.from(JSON.stringify(metadata,null,2)+'\n')};
 const work=path.join(ROOT,'build/movement-client-overlay',version,target.minecraft);fs.mkdirSync(work,{recursive:true});
 for(const[name,data]of Object.entries(updated)){const file=path.join(work,name);fs.mkdirSync(path.dirname(file),{recursive:true});fs.writeFileSync(file,data);}
 fs.writeFileSync(path.join(work,'updated.txt'),Object.keys(updated).join('\n')+'\n');
 const output=old.replace(`-${base}.jar`,`-${version}.jar`);
 fs.copyFileSync(old,output+'.building');
 execFileSync('C:/Program Files/7-Zip/7z.exe',['a','-tzip','-mx=6','-mmt=2','-scsUTF-8','-bso0','-bsp0',output+'.building','@updated.txt'],{cwd:work,windowsHide:true});
 fs.renameSync(output+'.building',output);
 const report=readJson(old.replace(/\.jar$/,'.report.json'));
 const bytes=fs.readFileSync(output);report.sha256=report.validation.sha256=sha256(bytes);
 let count=0;unzipSync(bytes,{filter:e=>{if(e.name.endsWith('.class'))count++;return false;}});
 report.validation.classes=count;report.gameRuntimeVerified=false;
 report.incrementalSourceBuild={baseVersion:base,baseSha256:expected.sha256,modules:target.minecraft==='1.8.9'?inputs:[],entries:Object.keys(updated),removed:[],untouchedCompressedEntriesPreserved:true,privateImagesBundled:false,movementModules:target.minecraft==='1.8.9'?['Eagle','KeepSprint']:[]};
 writeJson(output.replace(/\.jar$/,'.report.json'),report);
 console.log(`${target.minecraft}: ${Object.keys(updated).length} movement/metadata entries`);
}
