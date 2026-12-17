import fs from 'node:fs';
import path from 'node:path';
import {spawn} from 'node:child_process';
import {ROOT,readJson,writeJson} from './common.mjs';
const phase='native';
if(!['native','performance','distance-baseline','distance'].includes(phase))throw Error('Unknown phase');
const work=path.join(ROOT,'build/resourcepack-search');
const baseline=phase==='distance-baseline';
const manifest=path.join(ROOT,baseline?'build/admin-module-menu/artifacts.json':'build/resourcepack-search/artifacts.json');
const selected=process.argv.find(a=>a.startsWith('--versions='))?.slice(11).split(',');
const rows=readJson(manifest),versions=rows.map(r=>r.minecraft).filter(v=>(!process.argv.includes('--modern-only')||v!=='1.8.9')&&(!selected||selected.includes(v)));
const report={clientVersion:baseline?'0.1.52':'0.1.54',phase,results:[]};
let next=0,failed=false;
const file=path.join(work,phase+'-validation.json');
async function worker(){while(next<versions.length&&!failed){
 const mc=versions[next++],row=rows.find(r=>r.minecraft===mc);
 const flags=phase==='native'?['--resourcepack-search','--esp-state-regression','--window-size=1280x720']:
  ['--visual-render','--visual-performance','--steady-visual','--visual-targets=64','--window-size=2560x1440',...(phase.startsWith('distance')?['--visual-distance']:[])];
 const args=[path.join(ROOT,'build/inspection/run-admin-visuals.mjs'),mc,report.clientVersion,'--artifacts='+manifest,...flags,'--minecraft-font','--font-at-world','--skinlayers-off','--long-startup'];
 console.log('START '+phase+' '+mc);
 const child=spawn(process.execPath,args,{cwd:ROOT,windowsHide:true,stdio:['ignore','pipe','pipe']});
 let output='',stderr='';child.stdout.on('data',d=>output+=d);child.stderr.on('data',d=>stderr+=d);
 const code=await new Promise(resolve=>{child.once('error',e=>{stderr+=e.stack;resolve(-1)});child.once('close',resolve)});
 let result;try{result=JSON.parse(output.trim().split(/\r?\n/).at(-1))}catch{}
 const log=result?.log?fs.readFileSync(result.log,'utf8'):'';
 const measurements=[...log.matchAll(/BADLION_VISUAL_PERFORMANCE (\{[^\r\n]+\})/g)].map(m=>JSON.parse(m[1]));
 const passed=code===0&&result?.passed===true&&result.sha256===row.sha256&&result.resourcePackSearchPassed&&(phase==='native'||measurements.length===5);
 report.results.push({minecraft:mc,passed,exitCode:code,result,measurements,stderr});writeJson(file,report);
 console.log((passed?'PASS ':'FAIL ')+phase+' '+mc+' '+(result?.runDirectory??stderr.slice(-300)));
 if(!passed)failed=true;
}}
await Promise.all(Array.from({length:phase==='native'?2:1},worker));
report.passed=!failed&&report.results.length===versions.length;writeJson(file,report);
console.log(JSON.stringify({passed:report.passed,phase,file}));if(!report.passed)process.exitCode=1;
