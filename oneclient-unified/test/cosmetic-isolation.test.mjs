import test from 'node:test';
import assert from 'node:assert/strict';
import path from 'node:path';
import {ROOT,readJson,javaHome,command,download} from '../tools/common.mjs';
for (const legacy of [false,true]) test('UUID cosmetics and asynchronous render cache: '+(legacy?'legacy':'modern')+' Gson',async()=>{
    const runtime=readJson(path.join(ROOT,'build/runtime/classpath.json'));
    const gson=legacy?await download('https://repo.maven.apache.org/maven2/com/google/code/gson/gson/2.2.4/gson-2.2.4.jar',path.join(ROOT,'.cache/runtime-libs/gson-2.2.4.jar')):runtime.gson;
    const classes=path.join(ROOT,'build/runtime/isolation-tests-'+(legacy?'legacy':'modern'));
    const cp=[runtime.classes,gson].join(path.delimiter),java=javaHome();
    const log=path.join(ROOT,'build/logs/cosmetic-isolation-'+(legacy?'legacy':'modern')+'.log');
    assert.equal(await command(path.join(java,'bin/javac'),['--release','17','-cp',cp,'-d',classes,path.join(ROOT,'runtime/src/test/java/org/badlion/titans/CosmeticIsolationTest.java')],{log}),0);
    assert.equal(await command(path.join(java,'bin/java'),['-cp',[classes,cp].join(path.delimiter),'org.badlion.titans.CosmeticIsolationTest'],{log,timeoutMs:30000}),0);
});
