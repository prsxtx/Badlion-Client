import fs from 'node:fs';
import path from 'node:path';
import {spawn} from 'node:child_process';
import {ROOT,readJson,writeJson,sha256} from './common.mjs';

const work=path.join(ROOT,'build/esp-crash');
const rows=readJson(path.join(work,'artifacts.json'));
if(rows.length!==7||rows.some(r=>r.version!=='0.1.50'))throw Error('Expected seven hotfix candidates');
const report={clientVersion:'0.1.50',startedAt:new Date().toISOString(),results:[]};
const legacy=readJson(path.join(ROOT,'build/logs/tab-performance-1.8.9-0.1.50.json'));
const old=readJson(path.join(ROOT,'build/logs/tab-performance-1.8.9-0.1.49-regression-control-2.json'));
const oldText=fs.readFileSync(old.log,'utf8');
if(old.passed||!oldText.includes('ESP_STATE_LEAK: fullscreen VAO'))throw Error('Missing failing old-release state regression');
const legacyText=fs.readFileSync(legacy.log,'utf8');
if(!legacy.passed||legacy.sha256!==rows.find(r=>r.minecraft==='1.8.9').sha256||
   !legacyText.includes('BADLION_ESP_STATE_GUARD_PASS models=1000')||
   !legacyText.includes('BADLION_ESP_ALPHA_GUARD_PASS passes=1000')||
   (legacyText.match(/BADLION_ESP_VISIBLE_FIELD_PASS/g)??[]).length!==10||
   !legacyText.includes('BADLION_ADMIN_VISUAL_MODE_PASS ChamsCover models=4'))throw Error('Missing exact-hash crowded legacy regression');
report.regressionControl={passed:false,expectedFailure:true,runDirectory:old.runDirectory,logSha256:sha256(Buffer.from(oldText))};
report.results.push({minecraft:'1.8.9',passed:true,result:legacy,reusedExactHash:true});
const file=path.join(work,'native-validation.json');
const previous=fs.existsSync(file)?readJson(file):null;
const remaining=[];
for(const row of rows.filter(r=>r.minecraft!=='1.8.9')) {
    const prior=previous?.results?.find(r=>r.minecraft===row.minecraft);
    if(prior?.passed&&prior.result?.sha256===row.sha256&&prior.result?.screenshots?.length===18&&
        !/GL_STACK_UNDERFLOW|GL_STACK_OVERFLOW|OpenGL Error|Admin visual rendering failed/.test(fs.readFileSync(prior.result.log,'utf8'))) {
        report.results.push({...prior,reusedExactHash:true});console.log('REUSED VERIFIED '+row.minecraft);
    }else remaining.push(row);
}
let index=0,failed=false;
async function worker(){while(!failed&&index<remaining.length){
    const row=remaining[index++];console.log('START '+row.minecraft);
    const args=[path.join(ROOT,'build/inspection/run-admin-visuals.mjs'),row.minecraft,'0.1.50',
        '--artifacts='+path.join(work,'artifacts.json'),'--visual-render','--minecraft-font',
        '--font-at-world','--skinlayers-off','--window-size=854x480','--long-startup'];
    const child=spawn(process.execPath,args,{cwd:ROOT,windowsHide:true,stdio:['ignore','pipe','pipe'],
        env:{...process.env,JAVA_TOOL_OPTIONS:'-XX:ActiveProcessorCount=4'}});
    let output='',stderr='';child.stdout.on('data',d=>output+=d);child.stderr.on('data',d=>stderr+=d);
    const code=await new Promise(resolve=>{child.once('error',e=>{stderr+=e.stack;resolve(-1)});child.once('close',resolve)});
    let result;try{result=JSON.parse(output.trim().split(/\r?\n/).at(-1))}catch{}
    const text=result?.log?fs.readFileSync(result.log,'utf8'):'';
    const badGl=/GL_STACK_UNDERFLOW|GL_STACK_OVERFLOW|OpenGL Error|Admin visual rendering failed/.test(text);
    const passed=code===0&&result?.passed===true&&result.sha256===row.sha256&&result.visualRolesPassed&&
        result.visualRenderPassed&&result.screenshots?.length===18&&!badGl;
    report.results.push({minecraft:row.minecraft,passed,exitCode:code,result,stderr,badGl});
    writeJson(file,report);console.log((passed?'PASS ':'FAIL ')+row.minecraft);
    if(!passed)failed=true;
}}
await Promise.all([worker(),worker()]);
report.passed=!failed&&report.results.length===7;
report.completedAt=new Date().toISOString();writeJson(file,report);
console.log(JSON.stringify({passed:report.passed,nativeVersions:report.results.length,report:file}));
if(!report.passed)process.exitCode=1;
