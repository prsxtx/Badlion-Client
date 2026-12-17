import fs from 'node:fs';
import path from 'node:path';
import {createHash} from 'node:crypto';
import {pathToFileURL} from 'node:url';

export const digest=text=>createHash('sha256').update(text.replaceAll('\r\n','\n')).digest('hex');
const names=['server.mjs','premium.mjs'];
export function prepared(root,packageDir){
 const manifest=JSON.parse(fs.readFileSync(path.join(packageDir,'manifest.json'),'utf8'));
 if(manifest.version!==14||Object.keys(manifest.files).sort().join()!==[...names].sort().join())throw Error('Unexpected free-cosmetics package');
 if(!fs.lstatSync(path.join(root,'.adin-cosmetics-managed')).isFile())throw Error('Managed service marker missing');
 const plans=names.map(name=>{
  const target=path.join(root,name),source=path.join(packageDir,name),stat=fs.lstatSync(target);
  if(!stat.isFile()||stat.isSymbolicLink())throw Error('Unexpected service target');
  for(const suffix of ['.titans-v14-new','.titans-v14-restore'])if(fs.existsSync(target+suffix))throw Error('A prior update stage exists');
  const before=fs.readFileSync(target,'utf8'),after=fs.readFileSync(source,'utf8'),hashes=manifest.files[name];
  if(digest(after)!==hashes.after)throw Error('Package checksum mismatch');
  if(![hashes.before,hashes.after].includes(digest(before)))throw Error('Live service differs from the reviewed source; no files changed');
  return {target,before,after,stat,changed:digest(before)!==hashes.after};
 });
 const docker=fs.readFileSync(path.join(root,'Dockerfile'),'utf8');
 if(!docker.split('\n').some(line=>line.startsWith('COPY ')&&line.includes('--chown=')&&names.every(name=>line.includes(name))))throw Error('Expected existing owned service sources in Docker image');
 return plans;
}
export function apply(root,packageDir){
 const plans=prepared(root,packageDir),committed=[];
 try{
  for(const plan of plans.filter(item=>item.changed)){
   fs.writeFileSync(plan.target+'.titans-v14-new',plan.after,{flag:'wx',mode:plan.stat.mode&0o777});
   if(process.platform!=='win32')fs.chownSync(plan.target+'.titans-v14-new',plan.stat.uid,plan.stat.gid);
  }
  for(const plan of plans.filter(item=>item.changed)){fs.renameSync(plan.target+'.titans-v14-new',plan.target);committed.push(plan);}
 }catch(error){
  for(const plan of committed){fs.writeFileSync(plan.target+'.titans-v14-restore',plan.before,{flag:'wx',mode:plan.stat.mode&0o777});if(process.platform!=='win32')fs.chownSync(plan.target+'.titans-v14-restore',plan.stat.uid,plan.stat.gid);fs.renameSync(plan.target+'.titans-v14-restore',plan.target);}
  throw error;
 }finally{for(const plan of plans)if(fs.existsSync(plan.target+'.titans-v14-new'))fs.unlinkSync(plan.target+'.titans-v14-new');}
 return plans.filter(item=>item.changed).length;
}
if(process.argv[1]&&pathToFileURL(path.resolve(process.argv[1])).href===import.meta.url){
 const root=path.resolve(process.argv[2]??''),packageDir=path.resolve(process.argv[3]??'');
 if(root!=='/opt/adin-cosmetics')throw Error('Only the existing managed cosmetics service can be updated');
 if(process.argv[4]==='--check'){prepared(root,packageDir);console.log('Free-cosmetics hashes and targets validated. No files changed.');}
 else if(process.argv[4]==='--apply')console.log(`Free-cosmetics update applied to ${apply(root,packageDir)} source files. Data, certificates and bot were not changed.`);
 else throw Error('Choose --check or --apply');
}
