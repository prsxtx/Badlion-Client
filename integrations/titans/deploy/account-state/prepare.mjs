import fs from 'node:fs';
import path from 'node:path';
import {digest} from './install.mjs';
const repo=path.resolve(import.meta.dirname,'../../../..'),output=path.join(import.meta.dirname,'package');
fs.mkdirSync(output,{recursive:true});
const files={};
for(const [name,baseline] of [['server.mjs','service-v12.mjs'],['premium.mjs','premium-v12.mjs']]){
 const before=fs.readFileSync(path.join(repo,'docs/titans-port/baseline',baseline),'utf8');
 const after=fs.readFileSync(path.join(repo,'integrations/titans/src/service/cosmetics',name),'utf8');
 files[name]={before:digest(before),after:digest(after)};fs.writeFileSync(path.join(output,name),after.replaceAll('\r\n','\n'));
}
fs.writeFileSync(path.join(output,'manifest.json'),JSON.stringify({version:13,files},null,2)+'\n');
for(const name of ['install.mjs','update.sh','rollback.sh','verify.mjs'])fs.copyFileSync(path.join(import.meta.dirname,name),path.join(output,name));
console.log('Prepared the reviewed, two-file account-state update: '+output);
