import assert from 'node:assert/strict';
import {mkdtemp, writeFile, rm} from 'node:fs/promises';
import {join} from 'node:path';
import {tmpdir} from 'node:os';
import {createHash} from 'node:crypto';
import {createRanks, RANKS, hasInsiderAccess, canUseStaffCosmetics} from './ranks.mjs';
import {premiumRank} from './premium.mjs';
import {canHologram} from './holograms.mjs';
import {staffRank, createStaffCosmetics} from './staff-cosmetics.mjs';

assert.equal(RANKS.length, 11);
for (const rank of RANKS) {
  const insider = ['insider','insiderplus','mod','srmod','admin','owner','vip'].includes(rank);
  const staff = ['srmod','admin','owner','vip'].includes(rank);
  assert.equal(hasInsiderAccess(rank), insider, rank);
  assert.equal(premiumRank(rank), insider, rank);
  assert.equal(canHologram(rank), insider, rank);
  assert.equal(canUseStaffCosmetics(rank), staff, rank);
  assert.equal(staffRank({rank}), staff, rank);
}
assert.equal(staffRank(undefined), false);
for (const check of [premiumRank, canHologram, canUseStaffCosmetics]) assert.equal(check('owner'), check('admin'));
const directory = await mkdtemp(join(tmpdir(), 'badlion-owner-check-'));
try {
  const png = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVQIHWP4z8DwHwAFgAI/ScLbtAAAAABJRU5ErkJggg==','base64');
  await writeFile(join(directory,'fixture.png'), png);
  const image = {file:'fixture.png', sha256:createHash('sha256').update(png).digest('hex')};
  await writeFile(join(directory,'catalog.json'), JSON.stringify({format:1,entries:[{kind:'cape',id:'staff/photo_001',label:'Fixture',texture:image,preview:image}]}));
  let now = 1_000_000;
  const ranks = await createRanks({now:()=>now});
  const uuid = '12345678-1234-4234-8234-123456789abc';
  const grants = await createStaffCosmetics({directory,rank:id=>ranks.get(id),readProfile:()=>({cape:'staff/photo_001'}),now:()=>now});
  await ranks.assign({uuid,name:'RankProbe',rank:'owner',actor:'123456789012345678',durationSeconds:60});
  assert.equal(grants.exchange(uuid,{action:'catalog'}).entries.length, 1);
  now += 60_000;
  assert.equal(premiumRank(ranks.get(uuid).rank), false);
  assert.equal(canHologram(ranks.get(uuid).rank), false);
  assert.throws(()=>grants.exchange(uuid,{action:'catalog'}),error=>error.status===403);
} finally { await rm(directory,{recursive:true,force:true}); }
console.log('OWNER_ROLES_PASS eleven role policies; Owner equals Admin; expired Owner loses private access.');
