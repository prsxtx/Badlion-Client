import test from 'node:test';
import assert from 'node:assert/strict';
import path from 'node:path';
import {ROOT,javaHome,readJson,command,download} from '../tools/common.mjs';

for(const legacy of [false,true])test('Packaged Titans assets and selections work with '+(legacy?'legacy':'modern')+' Gson',async()=>{
 const runtime=readJson(path.join(ROOT,'build/runtime/classpath.json'));
 const gson=legacy?await download('https://repo.maven.apache.org/maven2/com/google/code/gson/gson/2.2.4/gson-2.2.4.jar',path.join(ROOT,'.cache/runtime-libs/gson-2.2.4.jar')):runtime.gson;
 const cp=[runtime.classes,gson].join(path.delimiter),classes=path.join(ROOT,'build/runtime/asset-tests-'+(legacy?'legacy':'modern'));
 const log=path.join(ROOT,'build/logs/titans-assets-'+(legacy?'legacy':'modern')+'.log'),java=javaHome();
 assert.equal(await command(path.join(java,'bin/javac'),['--release','17','-encoding','UTF-8','-cp',cp,'-d',classes,path.join(ROOT,'runtime/src/test/java/org/badlion/titans/TitansAssetsTest.java')],{log}),0,'See '+log);
 assert.equal(await command(path.join(java,'bin/java'),['-cp',[classes,cp].join(path.delimiter),'org.badlion.titans.TitansAssetsTest'],{log,timeoutMs:180000}),0,'See '+log);
});
