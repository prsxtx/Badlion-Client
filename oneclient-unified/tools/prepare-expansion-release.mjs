/** Prepare reviewed 0.1.56 assets locally. Publishing is a separate verified step. */
import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import {unzipSync,zipSync,strFromU8,strToU8} from 'fflate';
import {ROOT,readJson,writeJson} from './common.mjs';
import {buildMods} from './badlion-update.mjs';

const version='0.1.56',revision=52;
const report=path.join(ROOT,'build/expansion60-release');
const destination='D:/Badlion-Builds/0.1.56';
const packs=path.join(destination,'packs'),output=path.join(destination,'public');
const baselineDirectory='D:/Badlion-Builds/0.1.55';
const baseline=readJson(path.join(ROOT,'../docs/titans-port/artifacts-latest.json'));
const priorReceipt=readJson(path.join(ROOT,'../docs/titans-port/client-0.1.55-release.json'));
const artifacts=readJson(path.join(report,'artifacts.json'));
const matrix=readJson(path.join(report,'runtime-matrix.json'));
const ui=readJson(path.join(report,'native-validation.json'));
const digest=data=>crypto.createHash('sha256').update(data).digest('hex');
if(baseline.buildVersion!=='0.1.55'||!priorReceipt.published||priorReceipt.revision!==51)throw Error('Unreviewed baseline');
if(digest(fs.readFileSync(path.join(baselineDirectory,'public/mods.json')))!==priorReceipt.catalogSha256)throw Error('Baseline catalog changed');
if(artifacts.length!==7||new Set(artifacts.map(row=>row.minecraft)).size!==7||!matrix.completed||!matrix.passed||matrix.results.length!==7)throw Error('Seven final startup results are required');
for(const row of artifacts){
    if(row.version!==version||row.published||!row.nativeBytesPreserved)throw Error('Unexpected artifact state');
    if(!matrix.results.some(test=>test.minecraft===row.minecraft&&test.sha256===row.sha256&&test.passed))throw Error('Startup evidence differs: '+row.minecraft);
}
if(!ui.passed||ui.authenticated||!ui.isolated||!ui.audioMuted||ui.errors.length||!artifacts.some(row=>row.minecraft===ui.minecraft&&row.sha256===ui.sha256))throw Error('Final native menu evidence is required');
if(fs.existsSync(packs)||fs.existsSync(output))throw Error('Inspect the existing preparation before retrying; release assets are never silently replaced');
fs.mkdirSync(packs,{recursive:true});fs.mkdirSync(output,{recursive:true});
const entries=new Map();
for(const row of artifacts){
    const bytes=fs.readFileSync(row.artifact),sha=digest(bytes);
    if(sha!==row.sha256)throw Error('Artifact checksum changed: '+row.minecraft);
    const name=path.basename(row.artifact),relative=`files/${sha}/${name}`,target=path.join(output,relative);
    fs.mkdirSync(path.dirname(target),{recursive:true});fs.linkSync(row.artifact,target);
    entries.set(row.minecraft,{id:'badlion-client',path:'mods/'+name,hashes:{sha1:crypto.createHash('sha1').update(bytes).digest('hex'),sha512:crypto.createHash('sha512').update(bytes).digest('hex')},downloads:['https://169.58.79.130/badlion/'+relative],fileSize:bytes.length});
}
let count=0;
for(const file of fs.readdirSync(path.join(baselineDirectory,'packs')).filter(name=>name.endsWith('.mrpack')).sort()){
    const archive=unzipSync(fs.readFileSync(path.join(baselineDirectory,'packs',file)));
    const manifest=JSON.parse(strFromU8(archive['modrinth.index.json']));
    const mc=manifest.dependencies.minecraft,entry=entries.get(mc),prior=baseline.versions.find(row=>row.minecraft===mc);
    const candidates=manifest.files.filter(file=>file.id==='badlion-client');
    if(!entry||!prior||candidates.length!==1||candidates[0].hashes.sha1!==prior.sha1)throw Error('Unexpected baseline bundle: '+file);
    manifest.files[manifest.files.indexOf(candidates[0])]={...candidates[0],...entry};manifest.versionId=version;
    archive['modrinth.index.json']=strToU8(JSON.stringify(manifest));
    fs.writeFileSync(path.join(packs,file),zipSync(archive));count++;
}
if(count!==31)throw Error('Expected 31 existing bundle identities');
const keys=path.join(process.env.LOCALAPPDATA,'BadlionRelease/TitansVServer/keys');
buildMods(packs,revision,path.join(keys,'mods-private.pem'),output);
const rawKey=fs.readFileSync(path.join(keys,'mods-public.txt'),'utf8').trim();
const publicKey=crypto.createPublicKey({key:{kty:'OKP',crv:'Ed25519',x:Buffer.from(rawKey,'base64').toString('base64url')},format:'jwk'});
const envelope=readJson(path.join(output,'mods.json'));
if(!crypto.verify(null,Buffer.from(envelope.payload),publicKey,Buffer.from(envelope.signature,'base64')))throw Error('Prepared signature verification failed');
const payload=JSON.parse(envelope.payload);
if(payload.revision!==revision||payload.bundles.length!==31)throw Error('Prepared catalog changed');
fs.mkdirSync(path.join(destination,'keys'),{recursive:true});fs.copyFileSync(path.join(keys,'mods-public.txt'),path.join(destination,'keys/mods-public.txt'));
const receipt={clientVersion:version,revision,published:false,signatureVerified:true,packCount:count,assetCount:38,catalogSha256:digest(fs.readFileSync(path.join(output,'mods.json'))),baselineCatalogSha256:priorReceipt.catalogSha256,packs,public:output,artifacts,replayStatus:'Momentan noch in Arbeit'};
writeJson(path.join(report,'prepared.json'),receipt);
console.log(JSON.stringify({clientVersion:version,revision,published:false,packCount:count,signatureVerified:true}));
