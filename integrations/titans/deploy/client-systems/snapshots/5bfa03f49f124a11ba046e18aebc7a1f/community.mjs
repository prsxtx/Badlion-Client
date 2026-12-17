import { readFile, mkdir, writeFile, rename } from 'node:fs/promises';
import { dirname } from 'node:path';
import { randomBytes } from 'node:crypto';

export class CommunityError extends Error { constructor(status,message){super(message);this.status=status;} }
const fail=(message,status=422)=>{throw new CommunityError(status,message);};
const object=v=>v&&typeof v==='object'&&!Array.isArray(v);
const uuid=v=>typeof v==='string'&&/^[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}$/.test(v);
const text=(v,max,required=false)=>{if(typeof v!=='string'||v.length>max||/[\x00-\x1f\x7f\u00a7]/.test(v)||required&&!v.trim())fail('Invalid text');return v.trim();};

/** Verified-account reviews/moderation and explicitly shared, expiring friend workspaces. */
export async function createCommunity({file=null,now=Date.now,readConfig,friends=()=>[]}={}){
  let data={format:1,reviews:{},reports:[],verified:{},audit:[]},queue=Promise.resolve();
  if(file)try{const raw=await readFile(file,'utf8');if(Buffer.byteLength(raw)>16_000_000)throw Error('Community database too large');const loaded=JSON.parse(raw);if(loaded.format!==1||!object(loaded.reviews)||!Array.isArray(loaded.reports)||!object(loaded.verified)||!Array.isArray(loaded.audit))throw Error('Invalid community database');data=loaded;}catch(e){if(e.code!=='ENOENT')throw e;}
  const parties=new Map(),attempts=new Map();
  let botSeen=null,observed='unknown';const statusHistory=[];
  const serviceStatus=()=>{const bot=botSeen===null?'unknown':now()-botSeen<120_000?'online':'offline';if(bot!==observed){observed=bot;statusHistory.push({at:now(),bot});while(statusHistory.length>100)statusHistory.shift();}return {cosmetics:'online',bot,botSeen,history:structuredClone(statusHistory)};};
  const limit=id=>{const old=attempts.get(id),v=old&&now()-old.at<60_000?old:{at:now(),count:0};if(++v.count>30)fail('Too many community changes',429);attempts.set(id,v);if(attempts.size>10000)for(const [k,v]of attempts)if(now()-v.at>=60_000)attempts.delete(k);};
  const mutate=change=>{const work=queue.then(async()=>{const next=structuredClone(data),result=change(next),raw=JSON.stringify(next);if(Buffer.byteLength(raw)>15_000_000)fail('Community capacity reached',503);if(file){await mkdir(dirname(file),{recursive:true});await writeFile(file+'.tmp',raw,{mode:0o600});await rename(file+'.tmp',file);}data=next;return result;});queue=work.catch(()=>{});return work;};
  const cleanup=()=>{for(const [id,p]of parties)if(p.expiresAt<=now())parties.delete(id);};
  const findParty=(id,owner,invite=false)=>{cleanup();const p=parties.get(id);if(!p||!(owner in p.members)&&!(invite&&p.invites.includes(owner)))fail('Party unavailable',404);return p;};
  const partyView=(p,owner)=>owner&&!(owner in p.members)?{id:p.id,name:p.name,leader:p.leader,invited:true,expiresAt:p.expiresAt,revision:p.revision}:structuredClone(p);
  const config=(code,owner)=>{if(typeof code!=='string'||!/^TITANS-[A-Z0-9]{8}$/.test(code))fail('Invalid config code',400);return readConfig(code,owner);};
  return {
    async exchange(owner,name,input){
      if(!uuid(owner)||!/^[A-Za-z0-9_]{1,16}$/.test(name)||!object(input))fail('Verified account required',401);
      const action=input.action;cleanup();
      if(action==='serviceStatus')return serviceStatus();
      if(action==='reviews'){
        const entry=config(input.code,owner),reviews=Object.values(data.reviews[input.code]??{});
        return {authorVerified:entry.official===true||data.verified[entry.authorId]?.verified===true,average:reviews.length?reviews.reduce((n,r)=>n+r.rating,0)/reviews.length:0,total:reviews.length,reviews:reviews.sort((a,b)=>b.at-a.at).slice(0,50).map(r=>({author:r.name,rating:r.rating,comment:r.comment,at:r.at,mine:r.owner===owner}))};
      }
      if(action==='review'){
        const entry=config(input.code,owner);if(entry.mine)fail('Authors cannot rate their own configs');limit(owner);
        const rating=input.rating,comment=text(input.comment??'',400);if(!Number.isInteger(rating)||rating<1||rating>5)fail('Rating must be 1 to 5');
        return mutate(next=>{const reviews=next.reviews[input.code]??={};if(!reviews[owner]&&Object.keys(reviews).length>=1000)fail('Review limit reached',409);reviews[owner]={owner,name,rating,comment,at:now()};return {ok:true};});
      }
      if(action==='removeReview'){config(input.code,owner);limit(owner);return mutate(next=>{if(next.reviews[input.code])delete next.reviews[input.code][owner];return {ok:true};});}
      if(action==='report'){
        config(input.code,owner);limit(owner);const reason=text(input.reason,400,true);
        return mutate(next=>{if(next.reports.some(r=>r.owner===owner&&r.code===input.code&&r.state==='open'))return {ok:true};if(next.reports.length>=2000)fail('Report capacity reached',503);next.reports.push({id:randomBytes(9).toString('base64url'),owner,name,code:input.code,reason,state:'open',at:now()});return {ok:true};});
      }
      if(action==='parties')return {parties:[...parties.values()].filter(p=>owner in p.members||p.invites.includes(owner)).map(p=>partyView(p,owner))};
      limit(owner);
      if(action==='createParty'){
        if(parties.size>=500||[...parties.values()].filter(p=>owner in p.members).length>=3)fail('Party limit reached',409);
        const id=randomBytes(9).toString('base64url'),p={id,name:text(input.name,32,true),leader:owner,members:{[owner]:name},invites:[],points:[],materials:[],revision:1,expiresAt:now()+24*60*60*1000};parties.set(id,p);return {party:partyView(p)};
      }
      const p=findParty(input.party,owner,action==='respondInvite');
      if(action==='invite'){
        if(p.leader!==owner)fail('Only the leader can invite',403);if(!uuid(input.member)||!friends(owner).some(f=>f.uuid===input.member))fail('Invite a mutual Titans friend');
        if(Object.keys(p.members).length+p.invites.length>=8)fail('Party is full',409);if(!(input.member in p.members)&&!p.invites.includes(input.member))p.invites.push(input.member);p.revision++;return {party:partyView(p)};
      }
      if(action==='respondInvite'){
        if(!p.invites.includes(owner))fail('Invitation unavailable',404);if(typeof input.accept!=='boolean')fail('Accept must be boolean');
        if(input.accept&&!friends(p.leader).some(f=>f.uuid===owner))fail('Friendship no longer exists',403);
        p.invites=p.invites.filter(id=>id!==owner);if(input.accept){if(Object.keys(p.members).length>=8)fail('Party is full',409);p.members[owner]=name;}p.revision++;return {ok:true};
      }
      if(action==='leaveParty'){if(p.leader===owner)parties.delete(p.id);else{delete p.members[owner];p.revision++;}return {ok:true};}
      if(input.revision!==p.revision)fail('Party changed; refresh before editing',409);
      if(action==='sharePoint'){
        if(p.points.length>=20)fail('Waypoint limit reached',409);if(!object(input.point))fail('Invalid waypoint');const v=input.point;
        if(!/^[a-f0-9]{64}$/.test(v.world)||!/^minecraft:(overworld|the_nether|the_end)$/.test(v.dimension)||![v.x,v.y,v.z].every(Number.isInteger)||Math.abs(v.x)>30_000_000||Math.abs(v.z)>30_000_000||Math.abs(v.y)>4096)fail('Invalid waypoint');
        p.points.push({world:v.world,dimension:v.dimension,x:v.x,y:v.y,z:v.z,name:text(v.name,48,true),by:name});p.revision++;return {party:partyView(p)};
      }
      if(action==='materials'){
        if(!Array.isArray(input.materials)||input.materials.length>32)fail('Material list limit');
        const materials=input.materials.map(v=>{if(!object(v)||!/^minecraft:[a-z0-9_]{1,80}$/.test(v.item)||!Number.isInteger(v.count)||v.count<1||v.count>1_000_000||!Number.isInteger(v.done)||v.done<0||v.done>v.count)fail('Invalid material row');return {item:v.item,count:v.count,done:v.done};});
        p.materials=materials;p.revision++;return {party:partyView(p)};
      }
      fail('Unknown community action',404);
    },
    async admin(input){
      if(!object(input))fail('Invalid admin request');
      if(input.action==='botHeartbeat'){botSeen=now();return serviceStatus();}
      if(input.action==='services')return serviceStatus();
      if(input.action==='reports')return {reports:data.reports.filter(r=>r.state==='open').slice(0,50)};
      const actor=text(input.actor??'',24,true);if(!/^[0-9]{16,22}$/.test(actor))fail('Discord administrator ID required');
      if(input.action==='resolve')return mutate(next=>{const r=next.reports.find(r=>r.id===input.id);if(!r)fail('Report unavailable',404);r.state='resolved';r.resolvedBy=actor;r.resolvedAt=now();return {ok:true};});
      if(input.action==='verify'){
        if(!uuid(input.uuid)||typeof input.verified!=='boolean')fail('Invalid author verification');
        return mutate(next=>{next.verified[input.uuid]={verified:input.verified,actor,at:now()};next.audit.push({action:'verify',uuid:input.uuid,verified:input.verified,actor,at:now()});next.audit=next.audit.slice(-500);return {ok:true};});
      }
      fail('Unknown administrator action',404);
    },flush:()=>queue
  };
}
