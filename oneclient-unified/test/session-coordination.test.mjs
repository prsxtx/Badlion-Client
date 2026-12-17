import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import {spawn} from 'node:child_process';
import {ROOT,javaHome,readJson,command} from '../tools/common.mjs';

test('Rust and Java serialize the same UUID across processes; another account and released proofs remain usable',async t=>{
 const repo=path.resolve(ROOT,'..'),java=javaHome(),runtime=readJson(path.join(ROOT,'build/runtime/classpath.json'));
 const log=path.join(ROOT,'build/logs/session-coordination.log');
 // A cold Rust build can exceed three minutes on Windows. Use the normal build
 // timeout here and keep the short synchronization deadlines in the probe.
 assert.equal(await command('cargo',['+1.97.0','build','--locked','-p','oneclient_auth','--example','proof_lock_probe','-j2'],{cwd:repo,log}),0,'Compile proof probe: '+log);
 const directory=fs.mkdtempSync(path.join(ROOT,'build/runtime/proof-boundary-'));
 assert(directory.startsWith(path.resolve(ROOT,'build/runtime')+path.sep));
 t.after(()=>fs.rmSync(directory,{recursive:true,force:true}));
 const classes=path.join(directory,'classes');
 assert.equal(await command(path.join(java,'bin/javac'),['--release','17','-cp',runtime.classes,'-d',classes,path.join(ROOT,'runtime/src/test/java/org/badlion/titans/ProofLockProbe.java')],{log}),0);
 const uuid='11111111-1111-4111-8111-111111111111',other='22222222-2222-4222-8222-222222222222';
 const rust=path.resolve(repo,process.env.CARGO_TARGET_DIR || 'target','debug/examples/proof_lock_probe'+(process.platform==='win32'?'.exe':''));
 const env={...process.env,LOCALAPPDATA:directory};
 function probe(language,id,wait,hold){
  const executable=language==='rust'?rust:path.join(java,'bin/java');
  const args=language==='rust'?[id,String(wait),String(hold)]:['-cp',[classes,runtime.classes].join(path.delimiter),'org.badlion.titans.ProofLockProbe',id,String(wait),String(hold)];
  const child=spawn(executable,args,{env,windowsHide:true,stdio:['ignore','pipe','pipe']});let output='',errors='';
  const timer=setTimeout(()=>child.kill(),10000);
  const closed=new Promise((resolve,reject)=>{child.once('error',reject);child.once('close',code=>{clearTimeout(timer);resolve({code,output:output.trim(),errors});});});
  const acquired=new Promise((resolve,reject)=>{child.stdout.on('data',chunk=>{output+=chunk;if(output.includes('acquired'))resolve();});child.once('error',reject);child.once('close',()=>{if(!output.includes('acquired'))reject(Error('Holder failed: '+output+errors));});});
  // Waiting contenders are expected to report busy, so their readiness rejection is observed as well.
  acquired.catch(()=>{});child.stderr.on('data',chunk=>{errors+=chunk;});
  return {closed,acquired};
 }
 for(const [holder,contender] of [['rust','java'],['java','rust']]){
  const first=probe(holder,uuid,1000,1500);await first.acquired;
  const busy=await probe(contender,uuid,100,0).closed;assert.equal(busy.code,2,holder+' must block '+contender+': '+busy.errors);assert.equal(busy.output,'busy');
  const separate=await probe(contender,other,100,0).closed;assert.equal(separate.code,0,separate.errors);
  assert.equal((await first.closed).code,0);
  const released=await probe(contender,uuid,100,0).closed;assert.equal(released.code,0,released.errors);
 }
 for(const id of [uuid,other])assert.equal(fs.statSync(path.join(directory,'badlion-client/session-joins',id+'.lock')).size,0,'Proof files contain no credentials');
});
