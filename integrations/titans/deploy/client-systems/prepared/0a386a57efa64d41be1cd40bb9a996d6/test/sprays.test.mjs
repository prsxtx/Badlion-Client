import test from 'node:test';
import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { once } from 'node:events';
import { createSprays, SPRAY_TTL } from '../sprays.mjs';
import { createService } from '../server.mjs';

const A='11111111-1111-4111-8111-111111111111', B='22222222-2222-4222-8222-222222222222';
const query=()=>({scope:'a'.repeat(64),dimension:'minecraft:overworld',x:.5,y:65,z:.5,visible:[A,B]});
const placement=()=>({nonce:randomUUID(),design:'spray_0',bx:0,by:64,bz:0,face:2,cx:.5,cy:.5,cz:0,size:.95,rotation:0});
test('two accounts, server/dimension isolation, visible players, radius and exact 30 second expiry',()=>{
  let clock=1_000_000;const store=createSprays({ids:['spray_0'],now:()=>clock});
  const place=placement(),body={...query(),place};
  const first=store.exchange(A,body);assert.equal(first.sprays.length,1);assert.equal(first.sprays[0].owner,A);
  assert.equal(first.sprays[0].expiresAt,clock+SPRAY_TTL);assert.ok(!('scope' in first.sprays[0])&&!('nonce' in first.sprays[0]));
  clock+=1000;assert.equal(store.exchange(A,body).sprays[0].expiresAt,first.sprays[0].expiresAt);
  assert.equal(store.exchange(B,query()).sprays.length,1);
  for(const patch of [{scope:'b'.repeat(64)},{dimension:'minecraft:the_nether'},{visible:[B]},{x:100}])
    assert.equal(store.exchange(B,{...query(),...patch}).sprays.length,0);
  assert.throws(()=>store.exchange(A,{...query(),place:placement()}),e=>e.status===429);
  clock=first.sprays[0].expiresAt-1;assert.equal(store.exchange(B,query()).sprays.length,1);
  clock++;assert.equal(store.exchange(B,query()).sprays.length,0);
});
test('invalid art/coordinates, out-of-reach surfaces and bounded storage',()=>{
  const store=createSprays({ids:['spray_0'],now:()=>1000,capacity:1});
  for(const patch of [{design:'https://bad/image.png'},{cx:NaN},{size:100},{bx:8},{face:6},{rotation:4},{nonce:'x'}])
    assert.throws(()=>store.exchange(A,{...query(),place:{...placement(),...patch}}),e=>e.status===422);
  for(const patch of [{scope:'x'},{dimension:'../foo'},{x:Infinity},{visible:Array(129).fill(A)}])
    assert.throws(()=>store.exchange(A,{...query(),...patch}),e=>e.status===422);
  store.exchange(A,{...query(),place:placement()});
  assert.throws(()=>store.exchange(B,{...query(),place:placement()}),e=>e.status===503);
});
test('HTTP requires verified sessions and lets regular accounts use all 42 wings and 91 sprays',async t=>{
  let clock=Date.parse('2027-01-01T00:00:00Z');const service=await createService({file:null,friendFile:null,adminKey:"titans-loopback-test-secret-key-12345678",now:()=>clock,
    verifySession:async name=>({id:name==='AdinAlice'?A:B,name})});
  service.server.listen(0,'127.0.0.1');await once(service.server,'listening');
  t.after(()=>new Promise(resolve=>{service.server.close(resolve);service.server.closeIdleConnections();}));
  const root=`http://127.0.0.1:${service.server.address().port}`;
  async function call(path,body,token,method='POST'){
    const response=await fetch(root+path,{method,headers:{'Content-Type':'application/json',...(token?{Authorization:`Bearer ${token}`}:{})},body:body===undefined?undefined:JSON.stringify(body)});
    return {status:response.status,body:await response.json()};
  }
  async function login(uuid,name){const c=await call('/v1/auth/challenge',{uuid,name});return (await call('/v1/auth/verify',{challengeId:c.body.challengeId})).body.token;}
  assert.equal((await call('/v1/sprays',query())).status,401);
  const alice=await login(A,'AdinAlice'),bob=await login(B,'AdinBob');
  const catalog=(await call('/v1/catalog',undefined,null,'GET')).body;assert.equal(catalog.wings.length,42);assert.equal(catalog.sprays.length,91);
  assert.equal((await call('/v1/sprays',{...query(),place:{...placement(),design:'premium_royal'}},alice)).status,200);
  clock += 30_000;
  for(const wings of catalog.wings)assert.equal((await call('/v1/profile',{cape:null,shield:null,wings},alice,'PUT')).status,200);
  for(const design of catalog.sprays){
    const placed=await call('/v1/sprays',{...query(),place:{...placement(),design,owner:B}},alice);assert.equal(placed.status,200);
    const read=await call('/v1/sprays',query(),bob);assert.equal(read.body.sprays.length,1);assert.equal(read.body.sprays[0].owner,A);assert.equal(read.body.sprays[0].design,design);
    clock+=30_000;
    assert.equal((await call('/v1/sprays',query(),bob)).body.sprays.length,0);
  }
});
