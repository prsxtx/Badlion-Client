import fs from 'node:fs';
import path from 'node:path';
import {execFileSync} from 'node:child_process';
import {unzipSync} from 'fflate';
import {ROOT,readJson,writeJson,sha256} from './common.mjs';
import {successfulBuilds} from './build-reports.mjs';

const [base,version]=process.argv.slice(2);
if(![base,version].every(v=>/^0\.1\.\d+$/.test(v))||base===version)throw Error('Distinct base/output versions required');
const receipt=readJson(path.join(ROOT,`../docs/titans-port/client-${base}-release.json`));
const runtimeFile=readJson(path.join(ROOT,'build/runtime/classpath.json')).jar;
const runtime=unzipSync(fs.readFileSync(runtimeFile),{filter:e=>e.name.endsWith('.class')});
const matches=name=>name.startsWith('org/polyfrost/polyplus/')&&name.endsWith('.class');
function extract(bytes,result){
 const entries=unzipSync(bytes,{filter:e=>matches(e.name)||e.name==='fabric.mod.json'||e.name.endsWith('.jar')});
 for(const[name,data]of Object.entries(entries))if(matches(name))result[name]=data;
 const meta=entries['fabric.mod.json']&&JSON.parse(Buffer.from(entries['fabric.mod.json']).toString());
 for(const jar of meta?.jars??[])extract(entries[jar.file],result);
}
for(const target of readJson(path.join(ROOT,'config/versions.json'))){
 const old=path.join(ROOT,`dist/Badlion-Client-${target.minecraft}-${target.loader}-${base}.jar`);
 const before=fs.readFileSync(old),expected=receipt.versions.find(v=>v.minecraft===target.minecraft);
 if(sha256(before)!==expected.sha256)throw Error('Unverified baseline');
 const names=[];
 const metaFile=unzipSync(before,{filter:e=>{names.push(e.name);return e.name==='fabric.mod.json';}})['fabric.mod.json'];
 const meta=JSON.parse(Buffer.from(metaFile).toString());
 meta.version=meta.version.replace(`unified.${base}.`,`unified.${version}.`);meta.custom['oneclient-unified'].buildVersion=version;
 const fresh={},inputs=[];
 const compiled=successfulBuilds(target.minecraft).get('PolyPlus');if(!compiled)throw Error('No source build');
 for(const file of compiled.files){const bytes=fs.readFileSync(file);extract(bytes,fresh);inputs.push({module:'PolyPlus',artifact:file,sha256:sha256(bytes)});}
 if(!fresh['org/polyfrost/polyplus/client/titans/TitansStaffCosmetics.class'])throw Error('Missing staff gate');
 const removed=names.filter(n=>matches(n)&&!fresh[n]);
 const updated={...fresh,...runtime,'fabric.mod.json':Buffer.from(JSON.stringify(meta,null,2))};
 const work=path.join(ROOT,'build/staff-client-overlay',version,target.minecraft);fs.mkdirSync(work,{recursive:true});
 for(const[name,data]of Object.entries(updated)){const file=path.join(work,name);fs.mkdirSync(path.dirname(file),{recursive:true});fs.writeFileSync(file,data);}
 fs.writeFileSync(path.join(work,'updated.txt'),Object.keys(updated).join('\n')+'\n');
 fs.writeFileSync(path.join(work,'removed.txt'),removed.join('\n')+'\n');
 const output=old.replace(`-${base}.jar`,`-${version}.jar`);
 fs.copyFileSync(old,output+'.building');
 const zip='C:/Program Files/7-Zip/7z.exe';
 if(removed.length)execFileSync(zip,['d','-tzip','-scsUTF-8','-bso0','-bsp0',output+'.building','@removed.txt'],{cwd:work,windowsHide:true});
 execFileSync(zip,['a','-tzip','-mx=6','-mmt=2','-scsUTF-8','-bso0','-bsp0',output+'.building','@updated.txt'],{cwd:work,windowsHide:true});
 fs.renameSync(output+'.building',output);
 const report=readJson(old.replace(/\.jar$/,'.report.json'));
 const bytes=fs.readFileSync(output);report.sha256=report.validation.sha256=sha256(bytes);
 let count=0;unzipSync(bytes,{filter:e=>{if(e.name.endsWith('.class'))count++;return false;}});
 report.validation.classes=count;report.gameRuntimeVerified=false;
 report.incrementalSourceBuild={baseVersion:base,baseSha256:expected.sha256,modules:inputs,runtimeSha256:sha256(fs.readFileSync(runtimeFile)),entries:Object.keys(updated),removed,untouchedCompressedEntriesPreserved:true,privateImagesBundled:false};
 writeJson(output.replace(/\.jar$/,'.report.json'),report);
 console.log(`${target.minecraft}: preserved original compressed assets; ${Object.keys(updated).length} updated classes/metadata`);
}
