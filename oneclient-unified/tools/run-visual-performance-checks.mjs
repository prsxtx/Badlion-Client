import fs from 'node:fs';
import path from 'node:path';
import {spawn} from 'node:child_process';
import {ROOT,readJson,writeJson} from './common.mjs';
const work=path.join(ROOT,'build/visual-performance');
const rows=readJson(path.join(work,'artifacts.json'));
const phase=process.argv[2]??'visual';
const versions=phase==='visual'?rows.map(r=>r.minecraft):phase==='f5-smoke'?rows.filter(r=>r.minecraft!=='1.8.9').map(r=>r.minecraft):['1.8.9'];
const report={clientVersion:'0.1.51',phase,results:[]};let index=0,failed=false;
const file=path.join(work,phase+'-validation.json');
async function worker(){while(!failed&&index<versions.length){
 const mc=versions[index++];const row=rows.find(r=>r.minecraft===mc);
 const flags=phase==='visual'?['--visual-render',...(mc==='1.8.9'?['--esp-state-regression']:[])]:
     phase==='movement'?['--movement']:
     phase==='performance'?['--visual-render','--visual-performance','--steady-visual']:
     ['--f5','--frame-pacing','--f5-transition','--unthrottled','--esp-state-regression',...(phase==='f5'?['--steady-f5','--profile']:[])];
 const args=[path.join(ROOT,'build/inspection/run-admin-visuals.mjs'),mc,'0.1.51',
     '--artifacts='+path.join(work,'artifacts.json'),...flags,'--minecraft-font','--font-at-world',
     '--skinlayers-off',phase==='performance'?'--window-size=1920x1080':'--window-size=854x480','--long-startup'];
 console.log('START '+phase+' '+mc);
 const child=spawn(process.execPath,args,{cwd:ROOT,windowsHide:true,stdio:['ignore','pipe','pipe']});
 let output='',stderr='';child.stdout.on('data',d=>output+=d);child.stderr.on('data',d=>stderr+=d);
 const code=await new Promise(resolve=>{child.once('error',e=>{stderr+=e.stack;resolve(-1)});child.once('close',resolve)});
 let result;try{result=JSON.parse(output.trim().split(/\r?\n/).at(-1))}catch{}
 const text=result?.log?fs.readFileSync(result.log,'utf8'):'';
 const extra=phase==='movement'?text.includes('BADLION_HIT_REDUCTION_PASS'):true;
 const passed=code===0&&result?.passed===true&&result.sha256===row.sha256&&extra;
 const measurements=[...text.matchAll(/BADLION_VISUAL_PERFORMANCE (\{[^\r\n]+\})/g)].map(m=>JSON.parse(m[1]));
 report.results.push({minecraft:mc,passed,exitCode:code,result,measurements,stderr});writeJson(file,report);
 console.log((passed?'PASS ':'FAIL ')+phase+' '+mc+' '+(result?.runDirectory??stderr.slice(-300)));
 if(!passed)failed=true;
}}
await Promise.all(Array.from({length:['visual','f5-smoke'].includes(phase)?2:1},worker));
report.passed=!failed&&report.results.length===versions.length;writeJson(file,report);
console.log(JSON.stringify({passed:report.passed,phase,file}));if(!report.passed)process.exitCode=1;
