// Local protocol fixture: the official Mojang verifier is replaced by explicit test-only identities.
import http from 'node:http';
import {once} from 'node:events';
import {createService} from '../../../integrations/titans/src/service/cosmetics/server.mjs';

const identities = new Map([['11111111-1111-4111-8111-111111111111','AdinAlice'],['22222222-2222-4222-8222-222222222222','AdinBob']]);
const proofs = new Map(); let now = Date.now();
const adminKey = 'local-protocol-fixture-key-not-a-production-secret';
const service = await createService({file:null,friendFile:null,rankFile:null,staffDirectory:process.env.BADLION_TEST_STAFF_DIR,now:()=>now,adminKey,
  verifySession:async(name,serverId)=>proofs.get(serverId)?.name===name?proofs.get(serverId):null});
service.server.listen(0,'127.0.0.1'); await once(service.server,'listening');
const upstream = 'http://127.0.0.1:'+service.server.address().port;
const proxy = http.createServer(async(req,res)=>{
 try{
  if(req.url==='/__test/join'){
   let raw='';for await(const part of req)raw+=part;const body=JSON.parse(raw);
   if(identities.get(body.uuid)!==body.name||!/^[a-f0-9]{40}$/.test(body.serverId)){res.writeHead(400).end('{}');return;}
   proofs.set(body.serverId,{id:body.uuid,name:body.name});res.writeHead(200,{'Content-Type':'application/json'}).end('{}');return;
  }
  if(req.url==='/__test/advance'){
   let raw='';for await(const part of req)raw+=part;now+=JSON.parse(raw).millis;res.writeHead(200,{'Content-Type':'application/json'}).end('{}');return;
  }
  if(req.url==='/__test/grant'){
   let raw='';for await(const part of req)raw+=part;
   const result=await fetch(upstream+'/v1/admin/rank',{method:'PUT',headers:{'Content-Type':'application/json',Authorization:'Bearer '+adminKey},body:raw});
   res.writeHead(result.status,{'Content-Type':'application/json'}).end(await result.text());return;
  }
  if(req.url.startsWith('/wrong/')){res.writeHead(200,{'Content-Type':'application/json'}).end(JSON.stringify({challengeId:'a'.repeat(32),serverId:'b'.repeat(40),expiresAt:Date.now()+60000}));return;}
  if(req.url.startsWith('/redirect/')){res.writeHead(307,{Location:upstream+'/v1/auth/challenge'}).end('{}');return;}
  if(req.url.startsWith('/large/')){res.writeHead(200,{'Content-Type':'application/json'}).end(JSON.stringify({large:'x'.repeat(600000)}));return;}
  if(req.url.startsWith('/slow/')){res.writeHead(200,{'Content-Type':'application/json'});res.write('{"pending":"');return;}
  let body; if(!['GET','HEAD'].includes(req.method)){const chunks=[];for await(const part of req)chunks.push(part);body=Buffer.concat(chunks);}
  const response=await fetch(upstream+req.url,{method:req.method,headers:{'Content-Type':'application/json',...(req.headers.authorization?{Authorization:req.headers.authorization}:{})},body});
  res.writeHead(response.status,{'Content-Type':'application/json'}).end(await response.text());
 }catch{if(!res.headersSent)res.writeHead(500);res.end('{}');}
});
proxy.listen(0,'127.0.0.1');await once(proxy,'listening');
console.log(JSON.stringify({endpoint:'http://127.0.0.1:'+proxy.address().port}));
const stop=()=>{proxy.close();proxy.closeAllConnections();service.server.close();service.server.closeAllConnections();};
process.on('SIGTERM',stop);process.on('SIGINT',stop);
