import assert from 'node:assert/strict';
import {mkdtemp, writeFile, rm} from 'node:fs/promises';
import {join} from 'node:path';
import {tmpdir} from 'node:os';
import {createHash, randomBytes} from 'node:crypto';
import {once} from 'node:events';
import {createService} from './server.mjs';

// An isolated service: synthetic identities and key, no persistent user files.
const directory = await mkdtemp(join(tmpdir(), 'badlion-owner-http-'));
const id = '12345678-1234-4234-8234-123456789abc';
const viewer = '12345678-1234-4234-8234-123456789abd';
const key = randomBytes(32).toString('hex');
let now = Date.UTC(2026,10,23), service;
try {
  const png = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVQIHWP4z8DwHwAFgAI/ScLbtAAAAABJRU5ErkJggg==','base64');
  await writeFile(join(directory,'fixture.png'), png);
  const image = {file:'fixture.png',sha256:createHash('sha256').update(png).digest('hex')};
  await writeFile(join(directory,'catalog.json'),JSON.stringify({format:1,entries:[{kind:'cape',id:'staff/photo_001',label:'Fixture',texture:image,preview:image}]}));
  service = await createService({file:null,rankFile:null,friendFile:null,configFile:null,
    staffDirectory:directory, adminKey:key, now:()=>now,
    verifySession:async name=>name==='RankProbe'?{id,name}:name==='RankViewer'?{id:viewer,name}:null});
  service.server.listen(0,'127.0.0.1');
  await once(service.server,'listening');
  const base = 'http://127.0.0.1:'+service.server.address().port;
  async function request(path,method='GET',body,token,expected=200) {
    const response = await fetch(base+path,{method,headers:{'Content-Type':'application/json',...(token?{Authorization:'Bearer '+token}:{})},
      ...(body===undefined?{}:{body:JSON.stringify(body)}),signal:AbortSignal.timeout(5000)});
    const value=await response.json();
    assert.equal(response.status,expected,`${method} ${path}: ${value.error??response.status}`);
    return value;
  }
  async function authenticate(uuid,name) {
    const challenge=await request('/v1/auth/challenge','POST',{uuid,name});
    return (await request('/v1/auth/verify','POST',{challengeId:challenge.challengeId})).token;
  }
  async function rank(uuid,name,value,durationSeconds=null) {
    return request('/v1/admin/rank','PUT',{uuid,name,rank:value,durationSeconds,actor:'123456789012345678'},key);
  }
  const token=await authenticate(id,'RankProbe');
  const other=await authenticate(viewer,'RankViewer');
  await rank(viewer,'RankViewer','admin');
  const catalog=await request('/v1/rank-catalog');
  assert.equal(catalog.ranks.length,11);
  for(const role of catalog.ranks) {
    await rank(id,'RankProbe',role);
    const premium=['insider','insiderplus','mod','srmod','admin','owner','vip'].includes(role);
    const staff=['srmod','admin','owner','vip'].includes(role);
    const account=await request('/v1/account','GET',undefined,token);
    assert.equal(account.rank,role);
    assert.equal(account.premium.eligible,premium,role);
    const dashboard=await request('/v1/premium','POST',{action:'dashboard'},token);
    assert.equal(dashboard.eligible,premium,role);
    const privateCatalog=await request('/v1/staff-cosmetics','POST',{action:'catalog'},token,staff?200:403);
    if(staff) assert.equal(privateCatalog.entries.length,1);
    await request('/v1/profile','PUT',{cape:'staff/photo_001'},token,staff?200:403);
    const looks=await request('/v1/staff-cosmetics','POST',{action:'profiles',uuids:[id]},other);
    assert.equal(Boolean(looks.profiles[id]),staff,role);
    if(staff) {
      const asset=await request('/v1/staff-cosmetics','POST',{action:'asset',kind:'cape',id:'staff/photo_001',part:'texture'},token);
      assert.equal(asset.sha256,image.sha256);
    }
  }
  await rank(id,'RankProbe','owner',60);
  assert.equal((await request('/v1/account','GET',undefined,token)).premium.eligible,true);
  now+=60_000;
  const expired=await request('/v1/account','GET',undefined,token);
  assert.equal(expired.rank,'user');
  assert.equal(expired.premium.eligible,false);
  await request('/v1/staff-cosmetics','POST',{action:'catalog'},token,403);
  assert.deepEqual((await request('/v1/staff-cosmetics','POST',{action:'profiles',uuids:[id]},other)).profiles,{});
  console.log('OWNER_HTTP_PASS eleven ranks, account entitlements, premium dashboard, private catalog/assets, equip, viewer/wearer checks and expiry.');
} finally {
  if(service) {
    await new Promise((resolve,reject)=>{service.server.close(error=>error?reject(error):resolve());service.server.closeIdleConnections();});
    await service.flush();
  }
  await rm(directory,{recursive:true,force:true});
}
