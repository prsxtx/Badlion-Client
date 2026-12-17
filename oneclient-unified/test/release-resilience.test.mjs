import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import crypto from 'node:crypto';
import {zipSync,strToU8} from 'fflate';
import {buildBeta} from '../tools/badlion-update.mjs';

test('signed beta publishing keeps deterministic cohort fields and a distinct verified fallback',()=>{
  const root=fs.mkdtempSync(path.join(os.tmpdir(),'badlion-beta-rollout-'));
  try {
    for(const dir of ['new','old']) {
      fs.mkdirSync(path.join(root,dir));
      fs.writeFileSync(path.join(root,dir,'fixture.jar'),zipSync({'fabric.mod.json':strToU8(JSON.stringify({id:'oneclient_unified',custom:{'oneclient-unified':{minecraft:'26.2',loader:'fabric'}}})),'fixture.txt':strToU8(dir)}));
    }
    const {privateKey,publicKey}=crypto.generateKeyPairSync('ed25519');const key=path.join(root,'key.pem');
    fs.writeFileSync(key,privateKey.export({format:'pem',type:'pkcs8'}));
    const config=path.join(root,'rollout.json');
    fs.writeFileSync(config,JSON.stringify({rolloutPercent:20,rolloutSeed:'release-fixture-v1',fallbackJars:'old'}));
    assert.throws(()=>buildBeta(path.join(root,'new'),key,path.join(root,'not-ready'),config),/launcherReady/);
    fs.writeFileSync(config,JSON.stringify({rolloutPercent:20,rolloutSeed:'release-fixture-v1',fallbackJars:'old',launcherReady:true}));
    const output=path.join(root,'ready');buildBeta(path.join(root,'new'),key,output,config);
    const envelope=JSON.parse(fs.readFileSync(path.join(output,'beta.json')));
    assert(crypto.verify(null,Buffer.from(envelope.payload),publicKey,Buffer.from(envelope.signature,'base64')));
    const {builds}=JSON.parse(envelope.payload);
    assert.equal(builds.length,2);assert.equal(builds[0].rolloutPercent,20);assert.equal(builds[0].rolloutSeed,'release-fixture-v1');assert.equal(builds[1].rolloutPercent,100);
    assert.notEqual(builds[0].sha256,builds[1].sha256);
    for(const build of builds) assert.equal(crypto.createHash('sha256').update(fs.readFileSync(path.join(output,'files',build.sha256+'.jar'))).digest('hex'),build.sha256);
    buildBeta(path.join(root,'new'),key,path.join(root,'plain'));
    assert.equal(JSON.parse(JSON.parse(fs.readFileSync(path.join(root,'plain/beta.json'))).payload).builds[0].rolloutPercent,undefined);
  } finally {
    const resolved=fs.realpathSync(root),parent=fs.realpathSync(os.tmpdir());
    if(path.dirname(resolved)!==parent||!path.basename(resolved).startsWith('badlion-beta-rollout-'))throw Error('Unexpected temporary cleanup target');
    fs.rmSync(resolved,{recursive:true,force:true});
  }
});
