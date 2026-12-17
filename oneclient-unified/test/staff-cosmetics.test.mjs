import test from 'node:test';
import assert from 'node:assert/strict';
import path from 'node:path';
import fs from 'node:fs/promises';
import {createHash} from 'node:crypto';
import {deflateSync} from 'node:zlib';
import {crc32} from 'node:zlib';
import {spawn} from 'node:child_process';
import {createInterface} from 'node:readline';
import {ROOT,javaHome,readJson,command,download} from '../tools/common.mjs';

// A clean source checkout has no private photos. Exercise real PNG decoding at production dimensions.
async function staffDirectory(t){
 if(process.env.BADLION_TEST_STAFF_DIR)return path.resolve(process.env.BADLION_TEST_STAFF_DIR);
 const dir=await fs.mkdtemp(path.join(ROOT,'build/runtime/staff-fixture-'));
 t.after(()=>fs.rm(dir,{recursive:true,force:true}));
 function number(value){const out=Buffer.alloc(4);out.writeUInt32BE(value);return out;}
 function chunk(type,bytes){const body=Buffer.concat([Buffer.from(type),bytes]);return Buffer.concat([number(bytes.length),body,number(crc32(body))]);}
 async function asset(file,width,height){
  const header=Buffer.concat([number(width),number(height),Buffer.from([8,6,0,0,0])]);
  const pixels=Buffer.alloc((width*4+1)*height,255);
  for(let y=0;y<height;y++)pixels[y*(width*4+1)]=0;
  const png=Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),chunk('IHDR',header),chunk('IDAT',deflateSync(pixels)),chunk('IEND',Buffer.alloc(0))]);
  await fs.writeFile(path.join(dir,file),png);
  return {file,sha256:createHash('sha256').update(png).digest('hex')};
 }
 const preview=await asset('preview.png',80,128),entries=[];
 for(const kind of ['cape','shield'])entries.push({kind,id:'staff/photo_001',label:'Fixture',preview,texture:await asset(kind+'.png',kind==='cape'?1024:512,512)});
 await fs.writeFile(path.join(dir,'catalog.json'),JSON.stringify({format:1,entries}));
 return dir;
}

for(const legacy of [false,true])test('private staff cosmetics authenticate and transport actual textures with '+(legacy?'legacy':'modern')+' Gson',async t=>{
 const fixture=spawn(process.execPath,[path.join(ROOT,'test/fixtures/titans-service.mjs')],{env:{...process.env,BADLION_TEST_STAFF_DIR:await staffDirectory(t)},stdio:['ignore','pipe','pipe'],windowsHide:true});
 t.after(()=>fixture.kill());
 const endpoint=await new Promise((resolve,reject)=>{
  const timer=setTimeout(()=>{fixture.kill();reject(Error('Fixture startup timeout'));},10000);
  fixture.once('exit',code=>{clearTimeout(timer);reject(Error('Fixture exited '+code));});
  createInterface({input:fixture.stdout}).once('line',line=>{clearTimeout(timer);resolve(JSON.parse(line).endpoint);});
  fixture.stderr.on('data',chunk=>{clearTimeout(timer);reject(Error(chunk.toString()));});
 });
 const runtime=readJson(path.join(ROOT,'build/runtime/classpath.json'));
 const gson=legacy?await download('https://repo.maven.apache.org/maven2/com/google/code/gson/gson/2.2.4/gson-2.2.4.jar',path.join(ROOT,'.cache/runtime-libs/gson-2.2.4.jar')):runtime.gson;
 const cp=[runtime.classes,gson].join(path.delimiter),classes=path.join(ROOT,'build/runtime/staff-tests-'+(legacy?'legacy':'modern'));
 const log=path.join(ROOT,'build/logs/staff-protocol-'+(legacy?'legacy':'modern')+'.log'),java=javaHome();
 assert.equal(await command(path.join(java,'bin/javac'),['--release','17','-encoding','UTF-8','-cp',cp,'-d',classes,path.join(ROOT,'runtime/src/test/java/org/badlion/titans/StaffCosmeticsProtocolTest.java')],{log}),0,'See '+log);
 assert.equal(await command(path.join(java,'bin/java'),['-cp',[classes,cp].join(path.delimiter),'org.badlion.titans.StaffCosmeticsProtocolTest',endpoint],{log,timeoutMs:45000}),0,'See '+log);
});
