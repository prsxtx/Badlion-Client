import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';

const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'../../..');
const profile=path.join(root,'oneclient-unified/build/launcher-ui-tests',String(Date.now()));
fs.mkdirSync(path.join(profile,'titans-ranks'),{recursive:true});
const ranks=['user','insider','mod','srmod','admin','twitch','youtube','beta','vip','insiderplus','owner'],users={};
const now=Date.now();
for(const [index,rank] of ranks.entries()){
 const uuid='00000000-0000-4000-8000-'+String(index+1).padStart(12,'0');
 const name='Test'+rank[0].toUpperCase()+rank.slice(1);
 users[uuid]={id:uuid,username:name,access_token:'',refresh_token:'',expires:'2099-01-01T00:00:00Z',kind:'offline',signed_out:false};
 const eligible=['insider','mod','srmod','admin','vip','insiderplus','owner'].includes(rank);
 const rankExpiresAt=rank==='srmod'?now+180000:null;
 const state={uuid,name,now,rank,rankExpiresAt,premium:{eligible,passUntil:0,expiresAt:eligible?rankExpiresAt:0},validForSeconds:30};
 fs.writeFileSync(path.join(profile,'titans-ranks',uuid+'.json'),JSON.stringify({state,saved_at:now}));
}
const managedVersions = process.argv.includes('--managed-versions');
fs.writeFileSync(path.join(profile,'auth.json'),JSON.stringify({users,default_user:Object.keys(users)[managedVersions ? 4 : 1]}));
fs.writeFileSync(path.join(profile,'settings.json'),JSON.stringify({settings_version:2,seen_onboarding:true,declined_tos:true,
 titans_online_enabled:false,crash_reporting:false,discord_enabled:false,auto_update:false,run_in_background:false,
 show_tray_icon:false,dynamic_background_enabled:false,animations_enabled:false,data_dir:profile}));
const manifest={profile,fixtureOnly:true,containsRealAccounts:false,networkEntitlementsVerified:false,
 purpose:'Normal launcher UI: eleven rank icons, cached/unconfirmed presentation, account switch, expiry, offline state',created:new Date().toISOString()};
fs.writeFileSync(path.join(root,'docs/titans-port/launcher-ui-profile.json'),JSON.stringify(manifest,null,2)+'\n');
console.log(profile);
