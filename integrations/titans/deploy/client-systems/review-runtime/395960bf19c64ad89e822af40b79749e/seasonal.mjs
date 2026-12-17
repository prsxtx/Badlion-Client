import {readFile} from 'node:fs/promises';
const themes=JSON.parse(await readFile(new URL('./seasonal.json',import.meta.url),'utf8'));
// 31 December 2026, 00:00 Europe/Berlin (CET). Availability is permanent after release.
export const NEW_YEAR_RELEASE=Date.parse('2026-12-31T00:00:00+01:00');
const assets=new Map();for(const theme of themes)for(const id of ['collection/titans_'+theme.id,'titans_'+theme.id,'festive_'+theme.id,'festive_'+theme.id+'_pet'])assets.set(id,theme);
export function released(id,at){return !assets.get(id)?.newYear||at>=NEW_YEAR_RELEASE;}
export function seasonalStatus(at){return {now:at,unlockAt:NEW_YEAR_RELEASE,timeZone:'Europe/Berlin',unlocked:themes.filter(t=>!t.newYear||at>=NEW_YEAR_RELEASE).map(t=>t.id)};}
export function lockedSelection(value,at){return [value.cape,value.shield,value.wings,value.wardrobe?.hat,value.wardrobe?.companion,value.premium?.secondPet].some(id=>!released(id,at));}
export function publicSeasonal(value,at){
 if(!value||!lockedSelection(value,at))return value;
 const out={...value};for(const key of ['cape','shield','wings'])if(!released(out[key],at))out[key]=null;
 if(out.wardrobe){out.wardrobe={...out.wardrobe};for(const key of ['hat','companion'])if(!released(out.wardrobe[key],at))out.wardrobe[key]=null;}
 if(out.premium&&!released(out.premium.secondPet,at))out.premium={...out.premium,secondPet:null};return out;
}
