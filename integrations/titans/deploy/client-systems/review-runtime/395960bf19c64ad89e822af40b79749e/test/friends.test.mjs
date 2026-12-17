import test from 'node:test';
import assert from 'node:assert/strict';
import { mkdtemp, readFile, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { once } from 'node:events';
import { createFriends } from '../friends.mjs';
import { createService } from '../server.mjs';
const A='11111111-1111-4111-8111-111111111111', B='22222222-2222-4222-8222-222222222222', C='33333333-3333-4333-8333-333333333333';
async function store(options={}) { const value=await createFriends(options); await value.identify(A,'Alice');await value.identify(B,'Bob');await value.identify(C,'Charlie');return value; }
test('friendship requires recipient acceptance, supports rejection, cancellation and removal',async()=>{
  const f=await store();await f.request(A,'Bob');assert.equal(f.list(A).friends.length,0);assert.equal(f.list(B).incoming[0].uuid,A);
  await assert.rejects(f.respond(A,B,true));await f.respond(B,A,false);assert.equal(f.list(A).outgoing.length,0);
  await f.request(A,'Bob');await f.respond(B,A,true);assert.equal(f.list(A).friends[0].uuid,B);assert.equal(f.list(B).friends[0].uuid,A);
  await f.remove(A,B);assert.equal(f.list(B).friends.length,0);await f.request(A,'Bob');await f.remove(A,B);assert.equal(f.list(B).incoming.length,0);
});
test('presence is hidden by default, friends-only, explicit opt-in, expires and recovers',async()=>{
  let now=1000;const f=await store({now:()=>now});await f.request(A,'Bob');await f.respond(B,A,true);
  assert.equal(f.list(B).friends[0].online,false);await f.presence(A,true);assert.equal(f.list(B).friends[0].online,true);
  assert.deepEqual(f.list(C).friends,[]);now+=75_001;assert.equal(f.list(B).friends[0].online,false);
  await f.presence(A,true);assert.equal(f.list(B).friends[0].online,true);f.offline(A);assert.equal(f.list(B).friends[0].online,false);
  await f.presence(A,false);assert.equal(f.list(A).visible,false);
});
test('blocking removes links and pending requests; self and forged identities are rejected',async()=>{
  const f=await store();await assert.rejects(f.request(A,'Alice'));await assert.rejects(f.request(A,'Missing'));assert.throws(()=>f.request(A,'../evil'));
  await f.request(A,'Bob');await f.respond(B,A,true);await f.remove(B,A,true);assert.equal(f.list(A).friends.length,0);
  await assert.rejects(f.request(A,'Bob'));await assert.rejects(f.request(B,'Alice'));await assert.rejects(f.identify('fake','Alice'));
  await assert.rejects(f.presence(A,'true'));
});
test('atomic social persistence preserves opt-in but never keeps online status after restart',async()=>{
  const folder=await mkdtemp(join(tmpdir(),'titans-friends-'));const file=join(folder,'friends.json');const f=await store({file});
  await f.request(A,'Bob');await f.respond(B,A,true);await f.presence(A,true);await f.flush();
  const reopened=await createFriends({file});assert.equal(reopened.list(A).visible,true);assert.equal(reopened.list(B).friends[0].online,false);
  assert.equal((await readFile(file,'utf8')).includes('token'),false);
  await writeFile(file,'corrupt');await assert.rejects(createFriends({file}));assert.equal(await readFile(file,'utf8'),'corrupt');
});
test('renamed verified accounts keep UUID links and names are no longer aliases',async()=>{
  const f=await store();await f.request(A,'Bob');await f.respond(B,A,true);await f.identify(B,'NewBob');
  assert.equal(f.list(A).friends[0].name,'NewBob');await assert.rejects(f.request(C,'Bob'));await f.request(C,'NewBob');
  await f.identify(C,'Bob');assert.equal(f.list(C).incoming.length,0);
});
test('authenticated friend routes bind the actor to the bearer identity and wing updates remain compatible',async t=>{
  const service=await createService({file:null,verifySession:async name=>({Alice:{id:A,name},Bob:{id:B,name}})[name]});
  service.server.listen(0,'127.0.0.1');await once(service.server,'listening');t.after(async()=>{await new Promise(r=>{service.server.close(r);service.server.closeIdleConnections();});await service.flush();});
  const root=`http://127.0.0.1:${service.server.address().port}`;
  async function request(path,method='GET',body,token){const r=await fetch(root+path,{method,headers:{'Content-Type':'application/json',...(token?{Authorization:'Bearer '+token}:{})},body:body===undefined?undefined:JSON.stringify(body)});return {status:r.status,body:await r.json()};}
  async function login(uuid,name){const c=await request('/v1/auth/challenge','POST',{uuid,name});return (await request('/v1/auth/verify','POST',{challengeId:c.body.challengeId})).body.token;}
  const a=await login(A,'Alice'),b=await login(B,'Bob');assert.equal((await request('/v1/friends')).status,401);
  assert.equal((await request('/v1/friends/request','POST',{name:'Bob',uuid:B},a)).status,200);
  assert.equal((await request('/v1/friends/respond','POST',{uuid:A,accept:true},a)).status,404);
  assert.equal((await request('/v1/friends/respond','POST',{uuid:A,accept:true},b)).status,200);
  await request('/v1/friends/presence','PUT',{visible:true,uuid:B},a);
  assert.equal((await request('/v1/friends','GET',undefined,b)).body.friends[0].online,true);
  const wings={cape:null,shield:null,shieldSize:100,wings:'crimson_drake',wingsSize:125,wingsSpeed:150};
  assert.equal((await request('/v1/profile','PUT',wings,a)).status,200);
  const read=(await request('/v1/profiles','POST',{uuids:[A]})).body.profiles[A];assert.equal(read.wings,'crimson_drake');assert.equal(read.wingsSize,125);
  assert.equal((await request('/v1/profile','PUT',{...wings,wings:'file/private'},a)).status,422);
  assert.equal((await request('/v1/profile','PUT',{...wings,wingsSize:200},a)).status,422);
});
