import { readFile, mkdir, writeFile, rename } from 'node:fs/promises';
import { dirname } from 'node:path';
import { randomBytes } from 'node:crypto';

export class PremiumError extends Error { constructor(status,message){super(message);this.status=status;} }
const fail=(message,status=422)=>{throw new PremiumError(status,message);};
const object=v=>v&&typeof v==='object'&&!Array.isArray(v);
const uuid=v=>typeof v==='string'&&/^[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}$/.test(v);
const number=(v,min,max)=>{if(!Number.isSafeInteger(v)||v<min||v>max)fail('Number outside permitted range');return v;};
const text=(v,max,required=false)=>{if(typeof v!=='string'||[...v].length>max||/[\p{C}\p{Zl}\p{Zp}]/u.test(v)||required&&!v.trim())fail('Invalid premium text');return v.normalize('NFC').trim();};
const choose=(v,values)=>{if(!values.includes(v))fail('Unknown premium option');return v;};
export const premiumRank=rank=>['insider','mod','srmod','admin'].includes(rank);
export const EDITIONS=['royal','eclipse','verdant','astral'];
export const APPEARANCE={hologramEffect:['none','gradient','rainbow','pulse'],trail:['none','stars','blossoms','embers'],footprints:['none','snow','light','paws'],aura:['none','runes','orbit','halo'],welcome:['none','stars','ripple','embers'],shieldFx:['none','gears','flames','runes'],material:['matte','metal','crystal','glow'],charm:['none','star','crystal','lantern','comet'],edition:['none',...EDITIONS],petTrick:['none','wave','spin','bounce','sleep']};
export function cleanPremium(input,companions=[]){
 if(!object(input))fail('Invalid premium appearance');const out={};
 for(const [k,options]of Object.entries(APPEARANCE))out[k]=choose(input[k]??options[0],options);
 out.primary=number(input.primary??0xFFD369,0,0xFFFFFF);out.secondary=number(input.secondary??0x76D7FF,0,0xFFFFFF);
 out.petName=text(input.petName??'',16);out.secondPet=input.secondPet??null;if(out.secondPet!==null&&!companions.includes(out.secondPet))fail('Unknown second companion');
 out.badge=input.badge??true;if(typeof out.badge!=='boolean')fail('Invalid premium badge');
 out.trickNonce=number(input.trickNonce??0,0,Number.MAX_SAFE_INTEGER);out.trickAge=number(input.trickAge??0,0,6000);
 return out;
}

/** UUID-authenticated commerce-free ownership, consensual sharing and bounded private storage. */
export async function createPremium({file=null,now=Date.now,rank=()=>({rank:'user'}),friends=()=>[],validateOutfit,validateBackup,readProfile=()=>null,companions=[],emotes=['wave','dance','cheer','bow','clap','stretch']}={}){
 let data={format:1,users:{},shares:{},gifts:{},loans:{},polls:{},teams:{},events:{}},queue=Promise.resolve();
 if(file)try{const raw=await readFile(file,'utf8');if(Buffer.byteLength(raw)>32_000_000)throw Error('Premium database too large');const d=JSON.parse(raw);if(d.format!==1||!['users','shares','gifts','loans','polls','teams','events'].every(k=>object(d[k])))throw Error('Invalid premium database');data=d;}catch(e){if(e.code!=='ENOENT')throw e;}
 const rates=new Map(),heartbeats=new Map();
 const allowed=id=>premiumRank(rank(id).rank)||(data.users[id]?.passUntil??0)>now();
 const requirePremium=id=>{if(!allowed(id))fail('Insider or staff required',403);};
 const limit=id=>{const old=rates.get(id),r=old&&now()-old.at<60000?old:{at:now(),count:0};if(++r.count>60)fail('Too many premium changes',429);rates.set(id,r);if(rates.size>10000)for(const[k,v]of rates)if(now()-v.at>=60000)rates.delete(k);};
 const user=(d,id)=>d.users[id]??={card:{visible:false,bio:'',server:'',background:'night',frame:'gold',animated:false},wishes:[],owned:[],tickets:{},minutes:0,passUntil:0,backups:[],folders:{},beta:false,season:[]};
 const mutate=fn=>{const op=queue.then(async()=>{const d=structuredClone(data),result=fn(d);if(Object.keys(d.users).length>20000)fail('Premium capacity reached',503);const body=JSON.stringify(d);if(Buffer.byteLength(body)>30_000_000)fail('Premium capacity reached',503);if(file){await mkdir(dirname(file),{recursive:true});await writeFile(file+'.tmp',body,{mode:0o600});await rename(file+'.tmp',file);}data=d;return result;});queue=op.catch(()=>{});return op;};
 const mutual=(a,b)=>friends(a).some(f=>f.uuid===b);
 const edition=v=>choose(v,EDITIONS);
 const shareCode=type=>type+'-'+randomBytes(6).toString('hex').toUpperCase();
 const stage=id=>Math.min(3,1+Math.floor((data.users[id]?.minutes??0)/60));
 const owns=(id,item)=>data.users[id]?.owned.includes(item)||Object.values(data.loans).some(l=>l.to===id&&l.item===item&&l.accepted&&l.expiresAt>now());
 const publicCard=id=>{const u=data.users[id];return u?.card?.visible?{...u.card,wishes:[...u.wishes],rank:rank(id).rank,premium:allowed(id),profile:readProfile(id)}:null;};
 const season=()=>new Date(now()).getUTCFullYear()+'-'+String(Math.floor(new Date(now()).getUTCMonth()/3)+1);
 const allInvites=(items,id)=>Object.values(items).filter(x=>(x.owner===id||x.members?.includes(id)||x.invites?.includes(id))&&x.expiresAt>now());
 function appearance(id,input){if(!input)return null;const p=cleanPremium(input,companions);if(!allowed(id))return null;if(p.edition!=='none'&&!owns(id,p.edition))p.edition='none';if(p.charm==='comet'&&!data.users[id]?.beta)p.charm='none';return {...p,petStage:stage(id)};}
 function safeOutfit(value){if(!object(value))fail('Invalid outfit');const p=validateOutfit(value);delete p.hologram;delete p.updatedAt;return p;}
 async function exchange(id,name,input){
  if(!uuid(id)||!/^[A-Za-z0-9_]{1,16}$/.test(name)||!object(input))fail('Verified account required',401);
  const action=input.action;
  if(action==='dashboard'){
   const u=data.users[id]??{card:{visible:false},wishes:[],owned:[],tickets:{},minutes:0,backups:[],folders:{},beta:false,season:[],passUntil:0};
   return {now:now(),eligible:allowed(id),petStage:stage(id),minutes:u.minutes,card:u.card,wishes:u.wishes,owned:u.owned,tickets:u.tickets,passUntil:u.passUntil,beta:u.beta,folders:u.folders,season:season(),claimed:u.season.includes(season()),backups:u.backups.map(({id,label,at})=>({id,label,at})),gifts:Object.values(data.gifts).filter(g=>g.to===id||g.from===id),loans:Object.values(data.loans).filter(l=>(l.to===id||l.from===id)&&l.expiresAt>now()),events:allInvites(data.events,id),teams:allInvites(data.teams,id),polls:Object.values(data.polls).filter(p=>p.endsAt>now()).map(p=>({id:p.id,title:p.title,options:p.options,endsAt:p.endsAt,choice:p.votes[id]??null,counts:p.options.map((_,i)=>Object.values(p.votes).filter(v=>v===i).length)})),friends:friends(id).map(f=>({uuid:f.uuid,name:f.name}))};
  }
  if(action==='card'){if(!uuid(input.uuid))fail('Invalid player');return {card:publicCard(input.uuid)};}
  if(action==='readShare'){const entry=data.shares[input.code];if(!entry)fail('Share unavailable',404);return {kind:entry.kind,name:entry.name,value:entry.value};}
  if(action==='backup'){const b=data.users[id]?.backups.find(b=>b.id===input.id);if(!b)fail('Backup unavailable',404);return {backup:structuredClone(b)};}
  if(action==='eventStatus'){const e=data.events[input.id];if(!e||e.expiresAt<=now()||!e.members.includes(id)&&!e.invites.includes(id))fail('Event unavailable',404);return {now:now(),event:e};}
  limit(id);
  if(action==='respondGift')return mutate(d=>{
   const g=d.gifts[input.id];if(!g||g.to!==id||g.state!=='pending')fail('Gift unavailable',404);if(typeof input.accept!=='boolean')fail('Accept must be boolean');
   const sender=user(d,g.from),target=user(d,id);g.state=input.accept?'accepted':'declined';
   if(input.accept){if(g.item==='premium_30d')target.passUntil=Math.max(now(),target.passUntil)+30*86400000;else if(!target.owned.includes(g.item))target.owned.push(g.item);}else sender.tickets[g.item]=(sender.tickets[g.item]??0)+1;return {ok:true};
  });
  if(action==='respondLoan')return mutate(d=>{const l=d.loans[input.id];if(!l||l.to!==id||l.expiresAt<=now()||l.accepted)fail('Loan unavailable',404);if(typeof input.accept!=='boolean')fail('Accept must be boolean');if(input.accept)l.accepted=true;else delete d.loans[input.id];return {ok:true};});
  if(action==='respondEvent')return mutate(d=>{const e=d.events[input.id];if(!e||e.expiresAt<=now()||!e.invites.includes(id)||typeof input.accept!=='boolean')fail('Invitation unavailable',404);if(input.accept&&!mutual(e.owner,id))fail('Friendship required',403);e.invites=e.invites.filter(x=>x!==id);if(input.accept)e.members.push(id);return {ok:true};});
  if(action==='respondTeam')return mutate(d=>{const t=d.teams[input.id];if(!t||t.expiresAt<=now()||!t.invites.includes(id)||typeof input.accept!=='boolean')fail('Invitation unavailable',404);if(input.accept&&!mutual(t.owner,id))fail('Friendship required',403);t.invites=t.invites.filter(x=>x!==id);if(input.accept)t.members.push(id);return {ok:true};});
  if(action==='leaveEvent'||action==='leaveTeam')return mutate(d=>{const collection=action==='leaveEvent'?d.events:d.teams,e=collection[input.id];if(!e||!e.members.includes(id))fail('Unavailable',404);if(e.owner===id)delete collection[input.id];else e.members=e.members.filter(x=>x!==id);return {ok:true};});
  if(action==='heartbeat'){
   requirePremium(id);const previous=heartbeats.get(id);heartbeats.set(id,now());if(previous===undefined||now()-previous<30000)return {ok:true,petStage:stage(id)};
   return mutate(d=>{const u=user(d,id);u.minutes=Math.min(1000000,u.minutes+Math.min(45000,Math.max(0,now()-previous))/60000);return {ok:true,petStage:Math.min(3,1+Math.floor(u.minutes/60))};});
  }
  requirePremium(id);
  if(action==='saveCard'){
   const c=input.card;if(!object(c)||typeof c.visible!=='boolean'||typeof c.animated!=='boolean')fail('Invalid profile card');
   const card={visible:c.visible,bio:text(c.bio??'',100),server:text(c.server??'',64),background:choose(c.background??'night',['night','aurora','ember','sakura']),frame:choose(c.frame??'gold',['gold','silver','crystal']),animated:c.animated};
   return mutate(d=>{user(d,id).card=card;return {ok:true};});
  }
  if(action==='wishes'){if(!Array.isArray(input.items)||input.items.length>20)fail('Wish list limit');const items=[...new Set(input.items.map(edition))];return mutate(d=>{user(d,id).wishes=items;return {ok:true};});}
  if(action==='beta'){if(typeof input.enabled!=='boolean')fail('Invalid beta preference');return mutate(d=>{user(d,id).beta=input.enabled;return {ok:true};});}
  if(action==='claimSeason')return mutate(d=>{const u=user(d,id),s=season();if(u.season.includes(s))return {ok:true,item:u.owned.at(-1)};const item=EDITIONS[(new Date(now()).getUTCFullYear()+Math.floor(new Date(now()).getUTCMonth()/3))%4];u.season.push(s);u.season=u.season.slice(-40);if(!u.owned.includes(item))u.owned.push(item);return {ok:true,item};});
  if(action==='shareOutfit'||action==='sharePalette'){
   const kind=action==='shareOutfit'?'outfit':'palette',value=kind==='outfit'?safeOutfit(input.value):[number(input.primary,0,0xFFFFFF),number(input.secondary,0,0xFFFFFF)],label=text(input.name,32,true);
   return mutate(d=>{if(Object.values(d.shares).filter(s=>s.owner===id).length>=100||Object.keys(d.shares).length>=10000)fail('Share limit reached',409);const code=shareCode(kind==='outfit'?'LOOK':'COLOR');d.shares[code]={owner:id,kind,name:label,value,at:now()};return {code};});
  }
  if(action==='deleteShare')return mutate(d=>{if(d.shares[input.code]?.owner!==id)fail('Share unavailable',404);delete d.shares[input.code];return {ok:true};});
  if(action==='backupSave'){
   const value=validateBackup(input.value),label=text(input.label,40,true);
   return mutate(d=>{const u=user(d,id),b={id:shareCode('SAVE'),label,at:now(),value};u.backups.unshift(b);u.backups=u.backups.slice(0,20);return {id:b.id};});
  }
  if(action==='backupDelete')return mutate(d=>{const u=user(d,id);if(!u.backups.some(b=>b.id===input.id))fail('Backup unavailable',404);u.backups=u.backups.filter(b=>b.id!==input.id);return {ok:true};});
  if(action==='folder'){
   const code=text(input.code,80,true),folder=text(input.folder,24);if(!/^TITANS-[A-Z0-9]{8}$/.test(code))fail('Invalid config code');
   return mutate(d=>{const u=user(d,id);if(Object.keys(u.folders).length>=200&&!Object.hasOwn(u.folders,code))fail('Folder limit');if(folder)u.folders[code]=folder;else delete u.folders[code];return {ok:true};});
  }
  if(action==='gift'){
   const to=input.to,item=choose(input.item,[...EDITIONS,'premium_30d']),note=text(input.note??'',80),wrap=choose(input.wrap??'gold',['gold','stars','hearts']);if(!uuid(to)||to===id||!mutual(id,to))fail('Choose a mutual friend');
   return mutate(d=>{const u=user(d,id);if((u.tickets[item]??0)<1)fail('No gift ticket available',409);if(Object.values(d.gifts).filter(g=>g.state==='pending'&&g.from===id).length>=20)fail('Pending gift limit',409);u.tickets[item]--;const gift=shareCode('GIFT');d.gifts[gift]={id:gift,from:id,fromName:name,to,item,note,wrap,state:'pending',at:now()};return {id:gift};});
  }
  if(action==='cancelGift')return mutate(d=>{const g=d.gifts[input.id];if(!g||g.from!==id||g.state!=='pending')fail('Gift unavailable',404);g.state='cancelled';const u=user(d,id);u.tickets[g.item]=(u.tickets[g.item]??0)+1;return {ok:true};});
  if(action==='lend'){
   const to=input.to,item=edition(input.item),hours=number(input.hours,1,168);if(!uuid(to)||to===id||!mutual(id,to))fail('Choose a mutual friend');
   return mutate(d=>{if(!user(d,id).owned.includes(item))fail('Only owned designs can be lent',403);if(Object.values(d.loans).some(l=>l.from===id&&l.item===item&&l.expiresAt>now()))fail('Design already on loan',409);const loan=shareCode('LOAN');d.loans[loan]={id:loan,from:id,fromName:name,to,item,accepted:false,expiresAt:now()+hours*3600000};return {id:loan};});
  }
  if(action==='createEvent'){
   const kind=choose(input.kind,['emote','duo','photo']),clip=choose(input.clip??'dance',emotes),invites=input.members;
   if(!Array.isArray(invites)||!invites.length||invites.length>(kind==='duo'?1:7)||new Set(invites).size!==invites.length||!invites.every(x=>uuid(x)&&x!==id&&mutual(id,x)))fail('Invite up to seven mutual friends');
   return mutate(d=>{for(const[k,e]of Object.entries(d.events))if(e.expiresAt<=now())delete d.events[k];if(Object.values(d.events).filter(e=>e.owner===id).length>=3||Object.keys(d.events).length>=500)fail('Event limit',409);const code=shareCode('EVENT');d.events[code]={id:code,owner:id,ownerName:name,kind,clip,members:[id],invites:[...invites],startsAt:null,expiresAt:now()+300000};return {id:code};});
  }
  if(action==='startEvent')return mutate(d=>{const e=d.events[input.id];if(!e||e.owner!==id||e.expiresAt<=now())fail('Event unavailable',404);if(e.startsAt!==null)fail('Already started',409);if(e.members.length<2||e.invites.length)fail('Wait for invitation responses',409);e.startsAt=now()+5000;return {now:now(),event:e};});
  if(action==='createTeam'){
   const label=text(input.name,24,true),outfit=safeOutfit(input.outfit),members=input.members;if(!Array.isArray(members)||members.length>7||!members.every(x=>uuid(x)&&x!==id&&mutual(id,x)))fail('Choose mutual friends');
   return mutate(d=>{for(const[k,t]of Object.entries(d.teams))if(t.expiresAt<=now())delete d.teams[k];if(Object.values(d.teams).filter(t=>t.owner===id).length>=3||Object.keys(d.teams).length>=500)fail('Team limit',409);const team=shareCode('TEAM');d.teams[team]={id:team,owner:id,name:label,outfit,members:[id],invites:[...new Set(members)],expiresAt:now()+7*86400000};return {id:team};});
  }
  if(action==='vote')return mutate(d=>{const p=d.polls[input.id];if(!p||p.endsAt<=now())fail('Poll closed',409);p.votes[id]=number(input.choice,0,p.options.length-1);return {ok:true};});
  fail('Unknown premium action',400);
 }
 async function admin(input){
  if(!object(input))fail('Invalid administrator request');
  if(input.action==='grant'){
   if(!uuid(input.uuid))fail('Invalid recipient');const item=choose(input.item,[...EDITIONS,'premium_30d']),quantity=number(input.quantity??1,1,100);const giftable=input.giftable??false;if(typeof giftable!=='boolean')fail('Invalid grant');
   return mutate(d=>{const u=user(d,input.uuid);if(giftable)u.tickets[item]=Math.min(1000,(u.tickets[item]??0)+quantity);else if(item==='premium_30d')u.passUntil=Math.max(now(),u.passUntil)+quantity*30*86400000;else if(!u.owned.includes(item))u.owned.push(item);return {ok:true};});
  }
  if(input.action==='poll'){
   const title=text(input.title,100,true);if(!Array.isArray(input.options)||input.options.length<2||input.options.length>6)fail('Two to six options required');const options=input.options.map(v=>text(v,40,true)),hours=number(input.hours??168,1,720);
   return mutate(d=>{if(Object.keys(d.polls).length>=100)fail('Poll limit');const id=shareCode('POLL');d.polls[id]={id,title,options,endsAt:now()+hours*3600000,votes:{}};return {id};});
  }
  fail('Unknown premium administrator action',400);
 }
 // Account reads do not publish a cosmetic profile or mutate premium storage.
 const entitlements=id=>{
  const grant=rank(id),fromRank=premiumRank(grant.rank),passUntil=data.users[id]?.passUntil??0,eligible=allowed(id);
  const expiresAt=!eligible?0:fromRank&&grant.rankExpiresAt===null?null:Math.max(fromRank?grant.rankExpiresAt??0:0,passUntil);
  return {eligible,passUntil,expiresAt};
 };
 return {exchange,admin,allowed,appearance,publicCard,stage,owns,entitlements,flush:()=>queue};
}
