"""Build the Admin Tools menu update on verified 0.1.51."""
import argparse,copy,hashlib,json,os,re,zipfile
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1];OUT=ROOT/'build/admin-module-menu';VERSION='0.1.52'
parser=argparse.ArgumentParser();parser.add_argument('--minecraft');args=parser.parse_args()
baseline=json.loads((ROOT.parent/'docs/titans-port/artifacts-latest.json').read_text());assert baseline['buildVersion']=='0.1.51'
build=json.loads((ROOT/'build/source-builds-PolyPlus-all.json').read_text())[0];assert build['status']=='built'
sprint=json.loads((ROOT/'build/source-builds-PolySprint-all.json').read_text())[0];assert sprint['status']=='built'
pattern=re.compile(r'^(?:org/polyfrost/polyplus/client/(?:PolyPlusConfig(?:\$[^/]*)?|admin/(?:AdminTools|AdminMovementModules)(?:\$[^/]*)?|admin/input/AdminBindings(?:\$[^/]*)?|gui/(?:AdminToolsPage|AdminToolsPageKt|AdminBindControlsKt|AdminExistingModuleSettingsKt|ComposableSingletons\$AdminToolsPageKt|ComposableSingletons\$AdminBindControlsKt|ComposableSingletons\$AdminExistingModuleSettingsKt)(?:\$[^/]*)?))\.class$')
sprint_pattern=re.compile(r'^org/polyfrost/polysprint/(?:client/(?:PolySprintClient|NoJumpDelayConfig)(?:\$[^/]*)?|mixins/Mixin_NoJumpDelay)\.class$')
rows=[];OUT.mkdir(exist_ok=True)
for prior in baseline['versions']:
 mc=prior['minecraft']
 if args.minecraft and mc!=args.minecraft:continue
 oldpath=Path(prior['artifact'])
 with oldpath.open('rb') as stream:assert hashlib.file_digest(stream,'sha256').hexdigest()==prior['sha256']
 production=[Path(p) for p in build['artifacts'][mc] if Path(p).name.startswith('polyplus-')];assert len(production)==1
 with zipfile.ZipFile(oldpath) as old,zipfile.ZipFile(production[0]) as new:
  data={name:new.read(name) for name in new.namelist() if pattern.match(name) and (name not in old.namelist() or new.read(name)!=old.read(name))}
  assert 'org/polyfrost/polyplus/client/admin/AdminTools.class' in data
  jars=[Path(p) for p in sprint['artifacts'][mc] if Path(p).name.startswith('polysprint-')];assert len(jars)==1
  with zipfile.ZipFile(jars[0]) as movement:
   for name in movement.namelist():
    if sprint_pattern.match(name) and (name not in old.namelist() or movement.read(name)!=old.read(name)):data[name]=movement.read(name)
  assert 'org/polyfrost/polysprint/client/NoJumpDelayConfig.class' in data
  assert 'org/polyfrost/polysprint/mixins/Mixin_NoJumpDelay.class' in data
  meta=json.loads(old.read('fabric.mod.json'));meta['version']=meta['version'].replace('+unified.0.1.51.','+unified.0.1.52.');meta['custom']['oneclient-unified']['buildVersion']=VERSION
  data['fabric.mod.json']=(json.dumps(meta,indent=2)+'\n').encode();data['THIRD-PARTY-SOURCES.txt']=old.read('THIRD-PARTY-SOURCES.txt').replace(b'0.1.51',VERSION.encode())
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
  print(f'{mc}: Admin Tools candidate built; {len(data)-2} reviewed classes',flush=True)
manifest=OUT/'artifacts.json'
if args.minecraft and manifest.exists():rows+=[r for r in json.loads(manifest.read_text()) if r['minecraft']!=args.minecraft]
manifest.write_text(json.dumps(rows,indent=2)+'\n')
