"""Build the measured rendering/vanilla-hit-reduction update on verified 0.1.50."""
import argparse,copy,hashlib,json,os,re,zipfile,subprocess
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1];OUT=ROOT/'build/visual-performance';VERSION='0.1.51'
parser=argparse.ArgumentParser();parser.add_argument('--minecraft');args=parser.parse_args()
baseline=json.loads((ROOT.parent/'docs/titans-port/artifacts-latest.json').read_text());assert baseline['buildVersion']=='0.1.50'
build=json.loads((ROOT/'build/source-builds-PolyPlus-all.json').read_text())[0];assert build['status']=='built'
sprint=json.loads((ROOT/'build/source-builds-PolySprint-1.8.9.json').read_text())[0];assert sprint['status']=='built'
pattern=re.compile(r'^(?:org/polyfrost/polyplus/client/admin/visual/(?:NativeVisualRenderer|VisualGl|VisualGlState|VisualModels)(?:\$[^/]*)?|org/polyfrost/polyplus/client/admin/backtrack/LegacyModelState(?:\$[^/]*)?|org/polyfrost/polyplus/client/cosmetics/(?:CachedCape(?:\$[^/]*)?|render/CosmeticRenderLayer(?:\$[^/]*)?))\.class$')
rows=[];OUT.mkdir(exist_ok=True)
runtime_classes=OUT/'runtime-classes';runtime_classes.mkdir(exist_ok=True)
runtime_names=['org/badlion/titans/geometry/CapeFrames','org/badlion/titans/cosmetics/StaffCosmetics']
javac=Path(os.environ.get('JAVA_HOME',r'C:\Program Files\Java\jdk-25'))/'bin/javac.exe'
gson=json.loads((ROOT/'build/runtime/classpath.json').read_text())['gson']
subprocess.run([str(javac),'--release','17','-encoding','UTF-8','-proc:none','-cp',os.pathsep.join([baseline['versions'][0]['artifact'],gson]),'-d',str(runtime_classes),*[str(ROOT/'runtime/src/main/java'/(name+'.java')) for name in runtime_names]],check=True)
for prior in baseline['versions']:
 mc=prior['minecraft']
 if args.minecraft and mc!=args.minecraft:continue
 oldpath=Path(prior['artifact'])
 with oldpath.open('rb') as stream:assert hashlib.file_digest(stream,'sha256').hexdigest()==prior['sha256']
 production=[Path(p) for p in build['artifacts'][mc] if Path(p).name.startswith('polyplus-')];assert len(production)==1
 with zipfile.ZipFile(oldpath) as old,zipfile.ZipFile(production[0]) as new:
  data={name:new.read(name) for name in new.namelist() if pattern.match(name) and (name not in old.namelist() or new.read(name)!=old.read(name))}
  for name in runtime_names:
   data[name+'.class']=(runtime_classes/(name+'.class')).read_bytes()
  assert 'org/polyfrost/polyplus/client/admin/visual/NativeVisualRenderer.class' in data
  if mc=='1.8.9':
   for name in new.namelist():
    if re.match(r'org/polyfrost/polyplus/client/bedrock/render/BedrockAttachedModelRenderer(?:\$[^/]*)?\.class$',name) and (name not in old.namelist() or new.read(name)!=old.read(name)):data[name]=new.read(name)
   jars=[Path(p) for p in sprint['artifacts'][mc] if Path(p).name.startswith('polysprint-')];assert len(jars)==1
   with zipfile.ZipFile(jars[0]) as movement:
    for name in movement.namelist():
     if re.match(r'org/polyfrost/polysprint/client/(LegacyMovement|KeepSprintConfig)(?:\$[^/]*)?\.class$',name):data[name]=movement.read(name)
   assert 'org/polyfrost/polysprint/client/LegacyMovement.class' in data
  meta=json.loads(old.read('fabric.mod.json'));meta['version']=meta['version'].replace('+unified.0.1.50.','+unified.0.1.51.');meta['custom']['oneclient-unified']['buildVersion']=VERSION
  data['fabric.mod.json']=(json.dumps(meta,indent=2)+'\n').encode();data['THIRD-PARTY-SOURCES.txt']=old.read('THIRD-PARTY-SOURCES.txt').replace(b'0.1.50',VERSION.encode())
  target=OUT/f"Badlion-Client-{mc}-{prior['loader']}-{VERSION}.jar";temporary=target.with_suffix('.building.tmp')
  with oldpath.open('rb') as raw,zipfile.ZipFile(temporary,'w',zipfile.ZIP_DEFLATED,compresslevel=1) as archive:
   infos=old.infolist()
   for i,info in enumerate(infos):
    if info.filename in data:archive.writestr(info,data[info.filename]);continue
    entry=copy.copy(info);entry.header_offset=archive.fp.tell();end=infos[i+1].header_offset if i+1<len(infos) else old.start_dir;raw.seek(info.header_offset);remaining=end-info.header_offset
    while remaining:
     chunk=raw.read(min(remaining,4*1024*1024));assert chunk;archive.fp.write(chunk);remaining-=len(chunk)
    archive.filelist.append(entry);archive.NameToInfo[entry.filename]=entry;archive.start_dir=archive.fp.tell()
   for name in sorted(set(data)-set(old.namelist())):archive.writestr(name,data[name])
  with zipfile.ZipFile(temporary) as verified:
   assert all(verified.read(n)==v for n,v in data.items())
   assert {i.filename:(i.CRC,i.file_size,i.compress_size) for i in old.infolist() if i.filename not in data}=={i.filename:(i.CRC,i.file_size,i.compress_size) for i in verified.infolist() if i.filename not in data}
   assert not any(n.startswith('badlion/test/') for n in verified.namelist())
  os.replace(temporary,target)
  with target.open('rb') as stream:digest=hashlib.file_digest(stream,'sha256').hexdigest()
  rows.append({'minecraft':mc,'loader':prior['loader'],'artifact':str(target),'sha256':digest,'version':VERSION,'published':False,'baselineSha256':prior['sha256'],'nativeBytesPreserved':True,'changedEntries':sorted(data)})
  print(f'{mc}: performance candidate built; {len(data)-2} reviewed classes',flush=True)
manifest=OUT/'artifacts.json'
if args.minecraft and manifest.exists():rows+=[r for r in json.loads(manifest.read_text()) if r['minecraft']!=args.minecraft]
manifest.write_text(json.dumps(rows,indent=2)+'\n')
