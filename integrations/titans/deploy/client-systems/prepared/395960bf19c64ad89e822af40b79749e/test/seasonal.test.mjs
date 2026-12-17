import test from 'node:test';
import assert from 'node:assert/strict';
import {NEW_YEAR_RELEASE,released,seasonalStatus,lockedSelection,publicSeasonal} from '../seasonal.mjs';
test('Berlin New Year opens exactly at local midnight and stays available afterwards',()=>{
 assert.equal(new Date(NEW_YEAR_RELEASE).toISOString(),'2026-12-30T23:00:00.000Z');
 for(const id of ['collection/titans_newyear_midnight','titans_newyear_midnight','festive_newyear_midnight','festive_newyear_midnight_pet']){
  assert.equal(released(id,NEW_YEAR_RELEASE-1),false);assert.equal(released(id,NEW_YEAR_RELEASE),true);assert.equal(released(id,NEW_YEAR_RELEASE+86400000*365),true);
 }
 assert(released('collection/titans_winter_snowglobe',0));assert.equal(seasonalStatus(NEW_YEAR_RELEASE-1).unlocked.length,3);assert.equal(seasonalStatus(NEW_YEAR_RELEASE).unlocked.length,6);
});
test('pre-release reads remove every future visual without changing saved preferences',()=>{
 const input={cape:'collection/titans_newyear_midnight',shield:'titans_newyear_prism',wings:'festive_newyear_starlight',wardrobe:{hat:'festive_newyear_midnight',companion:'festive_newyear_prism_pet',sword:'ice_sword'},premium:{secondPet:'festive_newyear_starlight_pet',badge:false}};
 assert(lockedSelection(input,NEW_YEAR_RELEASE-1));const before=structuredClone(input),hidden=publicSeasonal(input,NEW_YEAR_RELEASE-1);
 for(const key of ['cape','shield','wings'])assert.equal(hidden[key],null);assert.equal(hidden.wardrobe.hat,null);assert.equal(hidden.wardrobe.companion,null);assert.equal(hidden.premium.secondPet,null);assert.equal(hidden.wardrobe.sword,'ice_sword');assert.deepEqual(input,before);
 assert.deepEqual(publicSeasonal(input,NEW_YEAR_RELEASE),input);
});
