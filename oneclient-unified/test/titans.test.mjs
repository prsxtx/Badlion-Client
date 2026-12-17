import test from 'node:test';
import assert from 'node:assert/strict';
import path from 'node:path';
import {spawn} from 'node:child_process';
import {createInterface} from 'node:readline';
import {ROOT,javaHome,readJson,command,download} from '../tools/common.mjs';

for(const legacy of [false,true])test('Titans Java protocol works with '+(legacy?'legacy':'modern')+' Gson against the actual service',async t=>{
 const fixture=spawn(process.execPath,[path.join(ROOT,'test/fixtures/titans-service.mjs')],{stdio:['ignore','pipe','pipe'],windowsHide:true});
 t.after(()=>fixture.kill());
 const endpoint=await new Promise((resolve,reject)=>{
  const timer=setTimeout(()=>{fixture.kill();reject(Error('Fixture startup timeout'));},10000);
  fixture.once('exit',code=>{clearTimeout(timer);reject(Error('Fixture exited '+code));});
  createInterface({input:fixture.stdout}).once('line',line=>{clearTimeout(timer);resolve(JSON.parse(line).endpoint);});
  fixture.stderr.on('data',chunk=>{clearTimeout(timer);reject(Error(chunk.toString()));});
 });
 const runtime=readJson(path.join(ROOT,'build/runtime/classpath.json'));
 const gson=legacy?await download('https://repo.maven.apache.org/maven2/com/google/code/gson/gson/2.2.4/gson-2.2.4.jar',path.join(ROOT,'.cache/runtime-libs/gson-2.2.4.jar')):runtime.gson;
 const cp=[runtime.classes,gson].join(path.delimiter),classes=path.join(ROOT,'build/runtime/titans-tests-'+(legacy?'legacy':'modern'));
 const log=path.join(ROOT,'build/logs/titans-protocol-'+(legacy?'legacy':'modern')+'.log'),java=javaHome();
 assert.equal(await command(path.join(java,'bin/javac'),['--release','17','-encoding','UTF-8','-cp',cp,'-d',classes,path.join(ROOT,'runtime/src/test/java/org/badlion/titans/TitansProtocolTest.java')],{log}),0,'See '+log);
 assert.equal(await command(path.join(java,'bin/java'),['-cp',[classes,cp].join(path.delimiter),'org.badlion.titans.TitansProtocolTest',endpoint],{log,timeoutMs:45000}),0,'See '+log);
});
