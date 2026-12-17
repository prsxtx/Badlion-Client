import test from 'node:test';
import assert from 'node:assert/strict';
import { mkdtemp,readFile,writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { createPremium,cleanPremium } from '../premium.mjs';
const A='11111111-1111-4111-8111-111111111111',B='22222222-2222-4222-8222-222222222222',C='33333333-3333-4333-8333-333333333333';
test('new catalog emotes can be invited while unknown group clips remain rejected',async()=>{
 const f=await fixture({emotes:['wave','heart_hands']});
 assert((await f.request('createEvent',{kind:'emote',clip:'heart_hands',members:[B]})).id);
 await assert.rejects(f.request('createEvent',{kind:'emote',clip:'unknown',members:[B]}));
});
async function fixture(extra={}){let clock=Date.UTC(2026,10,5),role='insider';const config={now:()=>clock,rank:id=>({rank:id===A?role:'user'}),friends:id=>id===A?[{uuid:B,name:'Bob'}]:id===B?[{uuid:A,name:'Alice'}]:[],companions:['fox'],validateOutfit:v=>({cape:v.cape??null,premium:v.premium??null}),validateBackup:v=>{if(!v||v.secret)throw Error('Invalid backup');return {config:v.config??{}};},...extra};const api=await createPremium(config);return {api,config,request:(action,body={},id=A)=>api.exchange(id,id===A?'Alice':id===B?'Bob':'Carol',{action,...body}),advance:ms=>clock+=ms,revoke:()=>role='user'};}
test('free appearance remains validated and private actions retain entitlement checks',async()=>{
 const f=await fixture();const p=cleanPremium({hologramEffect:'gradient',secondPet:'fox',edition:'royal',charm:'comet',petStage:1000,entitled:true},['fox']);assert.equal(p.petStage,undefined);assert.equal(f.api.appearance(A,p).petStage,1);assert.equal(f.api.appearance(B,p).edition,'royal');assert.equal(f.api.appearance(B,p).charm,'comet');
 for(const invalid of [{primary:-1},{petName:'x'.repeat(17)},{petName:'x\u202E'},{secondPet:'unknown'},{material:'injected'},{badge:'yes'},{trickAge:6001},{trickNonce:1.5}])assert.throws(()=>cleanPremium(invalid,['fox']));
 f.revoke();assert.equal(f.api.appearance(A,p).secondPet,'fox');await assert.rejects(f.request('sharePalette',{name:'x',primary:0,secondary:1}),{status:403});
});
test('owned designs, seasonal claims, tickets, gifts, decline refunds and double-spend protection',async()=>{
 const f=await fixture();const first=await f.request('claimSeason');assert.deepEqual(await f.request('claimSeason'),{ok:true,item:first.item});assert.equal((await f.request('dashboard')).owned.length,1);
 await assert.rejects(f.request('gift',{to:B,item:'royal'}),{status:409});
 await f.api.admin({action:'grant',uuid:A,item:'royal',giftable:true,quantity:1});
 const results=await Promise.allSettled([f.request('gift',{to:B,item:'royal',note:'Have fun',wrap:'stars'}),f.request('gift',{to:B,item:'royal'})]);assert.equal(results.filter(r=>r.status==='fulfilled').length,1);
 const g=results.find(r=>r.status==='fulfilled').value.id;await assert.rejects(f.request('respondGift',{id:g,accept:true},C),{status:404});
 await f.request('respondGift',{id:g,accept:false},B);assert.equal((await f.request('dashboard')).tickets.royal,1);
 const next=await f.request('gift',{to:B,item:'royal'});await f.request('respondGift',{id:next.id,accept:true},B);assert.equal(f.api.owns(B,'royal'),true);
 await assert.rejects(f.request('respondGift',{id:next.id,accept:true},B),{status:404});
 await f.api.admin({action:'grant',uuid:A,item:'premium_30d',giftable:true});const pass=await f.request('gift',{to:B,item:'premium_30d'});await f.request('respondGift',{id:pass.id,accept:true},B);assert.equal(f.api.allowed(B),true);f.advance(31*86400000);assert.equal(f.api.allowed(B),false);
});
test('loans require ownership and consent, expire and cannot be lent again',async()=>{
 const f=await fixture();await assert.rejects(f.request('lend',{to:B,item:'royal',hours:1}),{status:403});await f.api.admin({action:'grant',uuid:A,item:'royal'});
 const l=await f.request('lend',{to:B,item:'royal',hours:1});assert.equal(f.api.owns(B,'royal'),false);await assert.rejects(f.request('respondLoan',{id:l.id,accept:true},C),{status:404});
 await f.request('respondLoan',{id:l.id,accept:true},B);assert.equal(f.api.owns(B,'royal'),true);await assert.rejects(f.request('lend',{to:B,item:'royal',hours:1}),{status:409});f.advance(3600001);assert.equal(f.api.owns(B,'royal'),false);assert.equal(f.api.owns(A,'royal'),true);
});
test('private cloud histories, folders, cards, sharing and beta preferences persist without cross-account access',async()=>{
 const directory=await mkdtemp(join(tmpdir(),'titans-premium-')),file=join(directory,'premium.json'),f=await fixture({file});
 const b=await f.request('backupSave',{label:'Before changes',value:{config:{mode:'test'}}});await assert.rejects(f.request('backup',{id:b.id},B),{status:404});assert.equal((await f.request('backup',{id:b.id})).backup.value.config.mode,'test');
 await f.request('folder',{code:'TITANS-12345678',folder:'PvP'});await f.request('beta',{enabled:true});
 await f.request('saveCard',{card:{visible:false,bio:'Hello',server:'Lobby',animated:true,frame:'gold',background:'night'}});assert.equal((await f.request('card',{uuid:A},B)).card,null);
 await f.request('saveCard',{card:{visible:true,bio:'Hello',server:'Lobby',animated:true,frame:'gold',background:'night'}});await f.request('wishes',{items:['royal']});assert.equal((await f.request('card',{uuid:A},B)).card.bio,'Hello');
 const share=await f.request('shareOutfit',{name:'My outfit',value:{cape:'safe',token:'secret',hologram:'private'}});const shared=await f.request('readShare',{code:share.code},B);assert.deepEqual(shared.value,{cape:'safe',premium:null});
 const restored=await createPremium(f.config);const own=await restored.exchange(A,'Alice',{action:'dashboard'});assert.equal(own.beta,true);assert.equal(own.folders['TITANS-12345678'],'PvP');assert.equal(own.backups.length,1);
 await writeFile(file,'corrupt');await assert.rejects(createPremium(f.config));assert.equal(await readFile(file,'utf8'),'corrupt');
});
test('group emotes, duo/photo invitations, team outfits and polls require explicit consent',async()=>{
 const f=await fixture();await assert.rejects(f.request('createEvent',{kind:'emote',members:[C]}));
 const e=await f.request('createEvent',{kind:'duo',clip:'bow',members:[B]});await assert.rejects(f.request('eventStatus',{id:e.id},C),{status:404});await assert.rejects(f.request('startEvent',{id:e.id}),{status:409});
 await f.request('respondEvent',{id:e.id,accept:true},B);const start=await f.request('startEvent',{id:e.id});assert.equal(start.event.startsAt-start.now,5000);assert.equal((await f.request('eventStatus',{id:e.id},B)).event.members.length,2);await assert.rejects(f.request('startEvent',{id:e.id}),{status:409});
 const team=await f.request('createTeam',{name:'My team',outfit:{cape:'safe'},members:[B]});await f.request('respondTeam',{id:team.id,accept:true},B);assert.equal((await f.request('dashboard',{},B)).teams.length,1);
 const poll=await f.api.admin({action:'poll',title:'Next set?',options:['Dragons','Space'],hours:1});await assert.rejects(f.request('vote',{id:poll.id,choice:0},B),{status:403});await f.request('vote',{id:poll.id,choice:1});await f.request('vote',{id:poll.id,choice:0});assert.deepEqual((await f.request('dashboard')).polls[0].counts,[1,0]);
 f.advance(3600001);await assert.rejects(f.request('vote',{id:poll.id,choice:0}),{status:409});
});
test('pet progress counts observed time, not caller-provided time or offline elapsed time',async()=>{
 const f=await fixture();await f.request('heartbeat',{minutes:10000});f.advance(3600000);await f.request('heartbeat',{minutes:10000});const d=await f.request('dashboard');assert.equal(d.minutes,.75);assert.equal(d.petStage,1);
});
