import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import {execFileSync} from 'node:child_process';
import {parseArgs} from 'node:util';
import {ROOT,readJson} from './common.mjs';

const {values}=parseArgs({options:{version:{type:'string'},revision:{type:'string'},output:{type:'string'},'private-key':{type:'string'},'public-key':{type:'string'}}});
const version=values.version,revision=Number(values.revision);
if(!/^\d+\.\d+\.\d+$/.test(version??'')||!Number.isSafeInteger(revision)||revision<1||!values.output||!values['private-key']||!values['public-key'])
  throw Error('Use --version <reviewed release> --revision <positive integer> --output <rollback.json> --private-key <PEM> --public-key <base64 file>');
const directory=path.join(ROOT,'../docs/titans-port');
const published=readJson(path.join(directory,`client-${version}-release.json`));
const accepted=readJson(path.join(directory,`client-${version}-final-verification.json`));
if(published.clientVersion!==version||!published.published||!published.signatureVerified||accepted.clientVersion!==version||!accepted.published||!accepted.signatureVerified||accepted.sourceBuiltVersions!==7||accepted.verifiedHttpsFiles<38)
  throw Error('The previous release lacks published verification evidence.');
const targets=new Set(['1.8.9','1.21.1','1.21.10','1.21.11','26.1.2','26.2','26.3']);
const builds=[];
const python=process.env.UNIFIED_PYTHON??path.join(process.env.LOCALAPPDATA,'Programs/Python/Python312/python.exe');
for(const row of published.versions){
  if(!targets.delete(row.minecraft)||row.loader!==(row.minecraft==='1.8.9'?'ornithe':'fabric'))throw Error('Unexpected or duplicate rollback target');
  const hash=crypto.createHash('sha256');for await(const chunk of fs.createReadStream(row.artifact))hash.update(chunk);
  if(hash.digest('hex')!==row.sha256)throw Error('Rollback JAR differs from published evidence');
  const metadata=JSON.parse(execFileSync(python,['-c',"import json,sys,zipfile; print(zipfile.ZipFile(sys.argv[1]).read('fabric.mod.json').decode())",row.artifact],{windowsHide:true,encoding:'utf8'}));
  const custom=metadata.custom?.['oneclient-unified'];
  const file=`Badlion-Client-${row.minecraft}-${row.loader}-${version}.jar`;
  if(metadata.id!=='oneclient_unified'||custom?.minecraft!==row.minecraft||custom?.loader!==row.loader||custom?.buildVersion!==version||path.basename(row.artifact)!==file)
    throw Error('Rollback metadata does not match the reviewed release');
  builds.push({minecraft:row.minecraft,loader:row.loader,version,sha256:row.sha256,size:fs.statSync(row.artifact).size,file});
}
if(targets.size)throw Error('Missing reviewed rollback targets');
builds.sort((a,b)=>a.minecraft.localeCompare(b.minecraft));
const payload=JSON.stringify({channel:'badlion-client-rollback-v1',revision,reviewed:true,builds});
const key=crypto.createPrivateKey(fs.readFileSync(values['private-key']));
if(key.asymmetricKeyType!=='ed25519')throw Error('An Ed25519 release key is required');
const raw=Buffer.from(fs.readFileSync(values['public-key'],'utf8').trim(),'base64');
if(raw.length!==32)throw Error('Invalid public key');
const publicKey=crypto.createPublicKey({key:{kty:'OKP',crv:'Ed25519',x:raw.toString('base64url')},format:'jwk'});
const signature=crypto.sign(null,Buffer.from(payload),key);
if(!crypto.verify(null,Buffer.from(payload),publicKey,signature))throw Error('Signing key does not match the launcher public key');
const output=path.resolve(values.output);
if(path.basename(output)!=='rollback.json'||[values['private-key'],values['public-key']].some(value=>path.resolve(value)===output))throw Error('Output must be a separate rollback.json file');
fs.mkdirSync(path.dirname(output),{recursive:true});
const envelope=JSON.stringify({payload,signature:signature.toString('base64')})+'\n';
if(fs.existsSync(output)&&fs.readFileSync(output,'utf8')!==envelope)throw Error('Output already contains a different catalog; review it before replacement');
fs.writeFileSync(output,envelope,{flag:fs.existsSync(output)?'w':'wx'});
fs.writeFileSync(output+'.receipt.json',JSON.stringify({published:false,reviewedVersion:version,revision,signatureVerified:true,sourceReleaseEvidence:path.join(directory,`client-${version}-final-verification.json`),catalogSha256:crypto.createHash('sha256').update(envelope).digest('hex'),targets:builds.length},null,2)+'\n');
console.log(JSON.stringify({published:false,reviewedVersion:version,revision,signatureVerified:true,targets:builds.length}));
