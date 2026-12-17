import fs from 'node:fs';
import path from 'node:path';
import {spawn} from 'node:child_process';
import {ROOT,readJson,writeJson} from './common.mjs';
const work=path.join(ROOT,'build/admin-module-menu');
const rows=readJson(path.join(work,'artifacts.json'));
const phase=process.argv[2]??'menu';
const versions=phase==='menu'?rows.map(r=>r.minecraft):phase==='ui'?['1.8.9','26.3']:['1.8.9'];
const report={clientVersion:'0.1.52',phase,results:[]};let index=0,failed=false;
async function worker(){while(!failed&&index<versions.length){
 const mc=versions[index++],row=rows.find(r=>r.minecraft===mc);
 const flags=phase==='menu'?['--admin-menu']:phase==='ui'?['--admin-tools-ui','--ui-layout-only']:['--movement'];
 const args=[path.join(ROOT,'build/inspection/run-admin-visuals.mjs'),mc,'0.1.52','--artifacts='+path.join(work,'artifacts.json'),
   ...flags,'--esp-state-regression','--minecraft-font','--font-at-world','--skinlayers-off','--long-startup','--window-size=1280x720'];
 console.log('START '+phase+' '+mc);
 const child=spawn(process.execPath,args,{cwd:ROOT,windowsHide:true,stdio:['ignore','pipe','pipe']});
 let output='',stderr='';child.stdout.on('data',d=>output+=d);child.stderr.on('data',d=>stderr+=d);
 const code=await new Promise(resolve=>{child.once('error',e=>{stderr+=e.stack;resolve(-1)});child.once('close',resolve)});
 let result;try{result=JSON.parse(output.trim().split(/\r?\n/).at(-1))}catch{}
 const log=result?.log?fs.readFileSync(result.log,'utf8'):'';
 const marker=phase==='menu'?'BADLION_ADMIN_MENU_PASS':phase==='ui'?'BADLION_ADMIN_TOOLS_UI_PASS':'BADLION_HIT_REDUCTION_PASS';
 const passed=code===0&&result?.passed===true&&row.sha256===result.sha256&&log.includes(marker);
 report.results.push({minecraft:mc,passed,exitCode:code,result,stderr});
 writeJson(path.join(work,phase+'-validation.json'),report);
 console.log((passed?'PASS ':'FAIL ')+phase+' '+mc+' '+(result?.runDirectory??stderr.slice(-300)));
 if(!passed)failed=true;
}}
await Promise.all(Array.from({length:phase==='menu'?2:1},worker));
report.passed=!failed&&report.results.length===versions.length;
writeJson(path.join(work,phase+'-validation.json'),report);
console.log(JSON.stringify({passed:report.passed,phase}));if(!report.passed)process.exitCode=1;
