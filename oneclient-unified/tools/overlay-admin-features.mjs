import fs from 'node:fs';
import path from 'node:path';
import {execFileSync} from 'node:child_process';
import {createHash} from 'node:crypto';
import {unzipSync,zipSync} from 'fflate';
import {ROOT,readJson,writeJson,sha256} from './common.mjs';

const [base,version]=process.argv.slice(2);
if(![base,version].every(v=>/^0\.1\.\d+$/.test(v))||base===version)throw Error('Supply distinct base and output versions');
const receipt=readJson(path.join(ROOT,`../docs/titans-port/client-${base}-release.json`));
const builds=Object.fromEntries(['PolySprint','PolyNametag'].map(name=>{
 const entry=readJson(path.join(ROOT,`build/source-builds-${name}-all.json`))[0];
 if(entry.status!=='built')throw Error('Incomplete source build: '+name);return[name,entry];
}));
const runtime=unzipSync(fs.readFileSync(readJson(path.join(ROOT,'build/runtime/classpath.json')).jar),{filter:e=>/^org\/badlion\/client\/AdminFeatures(?:\$[^/]*)?\.class$/.test(e.name)});
if(!runtime['org/badlion/client/AdminFeatures.class'])throw Error('Missing administrator authority adapter');
for(const target of readJson(path.join(ROOT,'config/versions.json'))){
 const old=path.join(ROOT,`dist/Badlion-Client-${target.minecraft}-${target.loader}-${base}.jar`);
 const expected=receipt.versions.find(v=>v.minecraft===target.minecraft);
 if(sha256(fs.readFileSync(old))!==expected.sha256)throw Error('Unverified baseline');
 const metadata=JSON.parse(Buffer.from(unzipSync(fs.readFileSync(old),{filter:e=>e.name==='fabric.mod.json'})['fabric.mod.json']).toString());
 metadata.version=metadata.version.replace(`unified.${base}.`,`unified.${version}.`);
 metadata.custom['oneclient-unified'].buildVersion=version;
 const replaced={...runtime},sources=[],legacy={};
 for(const module of ['PolySprint','PolyNametag'])for(const file of builds[module].artifacts[target.minecraft]){
  const bytes=fs.readFileSync(file);sources.push({module,artifact:file,sha256:sha256(bytes)});
  const entries=unzipSync(bytes,{filter:e=>e.name.endsWith('.class')||e.name.endsWith('refmap.json')});
  if(Object.keys(entries).some(n=>n.endsWith('refmap.json')))throw Error('Review new refmap');
  for(const [name,data]of Object.entries(entries)){
   if(name==='org/polyfrost/polysprint/mixins/Mixin_NoJumpDelay.class'||
      /^org\/polyfrost\/polynametag\/(?:client\/AdminNametags|mixin\/client\/Mixin_(?:AdminSneakLiving|AdminSneakEntity|FixSneakingNametag)|plugin\/PolyNametagMixinPlugin)\.class$/.test(name))replaced[name]=data;
   if(name.startsWith('com/infloat/legacymousetweaks/'))legacy[name]=data;
  }
 }
 let mouseBytes,mouseVersion;
 if(target.minecraft==='1.8.9'){
  if(Object.keys(legacy).length!==3)throw Error('Incomplete legacy Mouse Tweaks port');
  mouseVersion='1.1.0+badlion.1';
  legacy['fabric.mod.json']=Buffer.from(JSON.stringify({schemaVersion:1,id:'mousetweaks',version:mouseVersion,name:'Mouse Tweaks',environment:'client',authors:['YaLTeR','infloat / ccosine'],contributors:['Badlion compatibility port'],license:['BSD-3-Clause','MIT'],mixins:['badlion-mouse-tweaks.mixins.json'],depends:{fabricloader:'>=0.16.0',minecraft:'1.8.9'}}));
  legacy['badlion-mouse-tweaks.mixins.json']=Buffer.from(JSON.stringify({required:true,minVersion:'0.8',package:'com.infloat.legacymousetweaks.mixin',compatibilityLevel:'JAVA_17',client:['GuiContainerMixin'],injectors:{defaultRequire:1}}));
  legacy['META-INF/licenses/MouseTweaks-BSD.txt']=fs.readFileSync(path.join(ROOT,'modules/PolySprint/LICENSE-MouseTweaks.txt'));
  legacy['META-INF/licenses/LegacyMouseTweaks-MIT.txt']=fs.readFileSync(path.join(ROOT,'modules/PolySprint/LICENSE-LegacyMouseTweaks.txt'));
  legacy['META-INF/badlion/legacy-mouse-tweaks-provenance.json']=fs.readFileSync(path.join(ROOT,'modules/PolySprint/mouse-tweaks-provenance.json'));
  mouseBytes=zipSync(legacy);
 }else{
  const entry=readJson(path.join(ROOT,'build/mouse-tweaks/releases.json')).find(x=>x.minecraft===target.minecraft);
  mouseBytes=fs.readFileSync(entry.file);mouseVersion=entry.version;
  if(createHash('sha512').update(mouseBytes).digest('hex')!==entry.hashes.sha512)throw Error('Upstream Mouse Tweaks checksum changed');
 }
 const nested=`META-INF/jars/badlion-mouse-tweaks-${target.minecraft}.jar`;
 if(metadata.jars?.some(x=>x.file.includes('mouse-tweaks')))throw Error('Mouse Tweaks already bundled');
 metadata.jars=[...(metadata.jars??[]),{file:nested}];
 replaced[nested]=mouseBytes;replaced['fabric.mod.json']=Buffer.from(JSON.stringify(metadata,null,2)+'\n');
 const work=path.join(ROOT,'build/admin-features',version,target.minecraft);
 for(const[name,data]of Object.entries(replaced)){
  const file=path.join(work,name);fs.mkdirSync(path.dirname(file),{recursive:true});fs.writeFileSync(file,data);
 }
 const output=old.replace(`-${base}.jar`,`-${version}.jar`);
 fs.copyFileSync(old,output+'.building');
 execFileSync('C:/Program Files/7-Zip/7z.exe',['a','-tzip','-mx=6','-mmt=2','-bso0','-bsp0',output+'.building',...Object.keys(replaced)],{cwd:work,windowsHide:true});
 fs.renameSync(output+'.building',output);
 const report=readJson(old.replace(/\.jar$/,'.report.json'));
 report.sha256=report.validation.sha256=sha256(fs.readFileSync(output));
 let count=0;unzipSync(fs.readFileSync(output),{filter:e=>{if(e.name.endsWith('.class'))count++;return false;}});
 report.validation.classes=count;report.gameRuntimeVerified=false;
 report.incrementalSourceBuild={baseVersion:base,baseSha256:expected.sha256,modules:sources,entries:Object.keys(replaced),adminOnlyFeatures:['NoJumpDelay','SneakNametags'],mouseTweaks:{version:mouseVersion,sha256:sha256(mouseBytes),nestedJar:nested}};
 writeJson(output.replace(/\.jar$/,'.report.json'),report);
 console.log(`${target.minecraft}: administrator features and Mouse Tweaks ${mouseVersion}`);
}
