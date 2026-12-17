import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import {prepared,apply} from './install.mjs';

const repo=path.resolve(import.meta.dirname,'../../../..'),packageDir=path.join(import.meta.dirname,'package');
function fixture(t){
 const root=fs.mkdtempSync(path.join(os.tmpdir(),'titans-account-update-'));t.after(()=>fs.rmSync(root,{recursive:true,force:true}));
 for(const [name,baseline] of [['server.mjs','service-v12.mjs'],['premium.mjs','premium-v12.mjs']])fs.copyFileSync(path.join(repo,'docs/titans-port/baseline',baseline),path.join(root,name));
 fs.copyFileSync(path.join(repo,'integrations/titans/src/service/cosmetics/Dockerfile'),path.join(root,'Dockerfile'));
 fs.writeFileSync(path.join(root,'.adin-cosmetics-managed'),'');
 fs.mkdirSync(path.join(root,'data'));fs.writeFileSync(path.join(root,'data/profiles.json'),'preserve-user-data');fs.writeFileSync(path.join(root,'bot-settings'),'preserve-bot-settings');
 return root;
}
test('preflight is read-only; apply changes exactly two reviewed sources and is idempotent',t=>{
 const root=fixture(t),before=fs.readFileSync(path.join(root,'server.mjs'),'utf8');
 assert.equal(prepared(root,packageDir).filter(v=>v.changed).length,2);assert.equal(fs.readFileSync(path.join(root,'server.mjs'),'utf8'),before);
 assert.equal(apply(root,packageDir),2);assert.equal(apply(root,packageDir),0);
 assert.equal(fs.readFileSync(path.join(root,'data/profiles.json'),'utf8'),'preserve-user-data');assert.equal(fs.readFileSync(path.join(root,'bot-settings'),'utf8'),'preserve-bot-settings');
 for(const name of ['server.mjs','premium.mjs'])assert.equal(fs.readFileSync(path.join(root,name),'utf8'),fs.readFileSync(path.join(packageDir,name),'utf8'));
 assert(!fs.readdirSync(root).some(v=>v.includes('titans-v13')));
});
test('unreviewed live source rejects the entire transaction before any write',t=>{
 const root=fixture(t),original=fs.readFileSync(path.join(root,'server.mjs'),'utf8');fs.appendFileSync(path.join(root,'premium.mjs'),'\n// later service change');
 assert.throws(()=>apply(root,packageDir),/differs from the reviewed source/);assert.equal(fs.readFileSync(path.join(root,'server.mjs'),'utf8'),original);
});
test('missing managed marker, unexpected Docker integration and old stages are rejected',t=>{
 const root=fixture(t);fs.unlinkSync(path.join(root,'.adin-cosmetics-managed'));assert.throws(()=>prepared(root,packageDir));
 fs.writeFileSync(path.join(root,'.adin-cosmetics-managed'),'');fs.writeFileSync(path.join(root,'server.mjs.titans-v13-new'),'prior');assert.throws(()=>prepared(root,packageDir),/prior update stage/);
 fs.unlinkSync(path.join(root,'server.mjs.titans-v13-new'));fs.writeFileSync(path.join(root,'Dockerfile'),'FROM node:24-alpine\n');assert.throws(()=>prepared(root,packageDir),/Docker image/);
});
test('package corruption fails before replacing a live file',t=>{
 const root=fixture(t),bad=path.join(root,'package');fs.cpSync(packageDir,bad,{recursive:true});fs.appendFileSync(path.join(bad,'premium.mjs'),'corrupted');
 const original=fs.readFileSync(path.join(root,'server.mjs'),'utf8');assert.throws(()=>apply(root,bad),/checksum/);assert.equal(fs.readFileSync(path.join(root,'server.mjs'),'utf8'),original);
});
test('directory targets are refused',t=>{
 const root=fixture(t);fs.unlinkSync(path.join(root,'premium.mjs'));fs.mkdirSync(path.join(root,'premium.mjs'));assert.throws(()=>prepared(root,packageDir),/Unexpected service target/);
});
