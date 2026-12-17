import assert from 'node:assert/strict';
import {once} from 'node:events';
import {pathToFileURL} from 'node:url';
const {createService}=await import(pathToFileURL(process.cwd()+'/server.mjs'));
const id='11111111-1111-4111-8111-111111111111';
const service=await createService({file:null,friendFile:null,adminKey:'verification-fixture-only-32-characters',verifySession:async name=>name==='FixtureUser'?{id,name}:null});
service.server.listen(0,'127.0.0.1');await once(service.server,'listening');
const endpoint='http://127.0.0.1:'+service.server.address().port;
async function request(route,body,token,method='POST'){
 const response=await fetch(endpoint+route,{method,headers:{'Content-Type':'application/json',...(token?{Authorization:'Bearer '+token}:{})},body:body===undefined?undefined:JSON.stringify(body)});
 return {status:response.status,body:await response.json()};
}
try{
 assert.equal((await request('/v1/account',undefined,undefined,'GET')).status,401);
 const challenge=await request('/v1/auth/challenge',{uuid:id,name:'FixtureUser'});assert.equal(challenge.status,200);
 const verified=await request('/v1/auth/verify',{challengeId:challenge.body.challengeId});assert.equal(verified.status,200);
 const account=await request('/v1/account',undefined,verified.body.token,'GET');assert.equal(account.status,200);assert.equal(account.body.uuid,id);assert.equal(account.body.rank,'user');assert.equal(account.body.premium.eligible,false);assert.equal(account.body.validForSeconds,30);
 const snapshot=await request('/v1/profiles',{uuids:[id]});assert.deepEqual(snapshot.body.profiles,{});
 console.log('Isolated account-state/authentication/profile/privacy checks passed; no production data opened.');
}finally{await new Promise(resolve=>{service.server.close(resolve);service.server.closeIdleConnections();});await service.flush();}
