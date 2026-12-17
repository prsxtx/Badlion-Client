"""Build resource pack search on the verified current client release."""
import argparse,copy,hashlib,json,os,re,zipfile
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT/'build/resourcepack-search'
VERSION='0.1.54'
parser=argparse.ArgumentParser();parser.add_argument('--minecraft');args=parser.parse_args()
baseline=json.loads((ROOT.parent/'docs/titans-port/artifacts-latest.json').read_text())
assert baseline['buildVersion']=='0.1.53'
build=json.loads((ROOT/'build/source-builds-PolyPlus-all.json').read_text())[0]
assert build['status']=='built'
pattern=re.compile(r'^org/polyfrost/polyplus/(?:client/resourcepack/ResourcePackSearch|mixin/client/MixinResourcePackSearch)(?:\$[^/]*)?\.class$')
rows=[];OUT.mkdir(exist_ok=True)
for prior in baseline['versions']:
    mc=prior['minecraft']
    if args.minecraft and mc!=args.minecraft:continue
    if mc not in {'1.8.9','1.21.1'}:
        rows.append({'minecraft':mc,'loader':prior['loader'],'artifact':prior['artifact'],'sha256':prior['sha256'],'version':VERSION,'artifactVersion':'0.1.53','published':False,'baselineSha256':prior['sha256'],'nativeBytesPreserved':True,'changedEntries':[],'nativeSearchAlreadyAvailable':True})
        continue
    oldpath=Path(prior['artifact'])
    with oldpath.open('rb') as stream:assert hashlib.file_digest(stream,'sha256').hexdigest()==prior['sha256']
    production=list((ROOT/'modules/PolyPlus/versions'/(mc+'-'+prior['loader'])/'build/libs').glob('polyplus-1.4.6+'+mc+'.jar'))
    assert len(production)==1
    with zipfile.ZipFile(oldpath) as old,zipfile.ZipFile(production[0]) as new:
        data={name:new.read(name) for name in new.namelist() if pattern.match(name) and (name not in old.namelist() or new.read(name)!=old.read(name))}
        assert 'org/polyfrost/polyplus/mixin/client/MixinResourcePackSearch.class' in data
        mixins=json.loads(old.read('mixins.polyplus.json'))
        assert 'client.MixinResourcePackSearch' not in mixins['client']
        mixins['client'].append('client.MixinResourcePackSearch')
        data['mixins.polyplus.json']=(json.dumps(mixins,indent=2)+'\n').encode()
        for name in ['en_us.json','de_de.json','en_US.lang','de_DE.lang']:
            resource='assets/polyplus/lang/'+name
            if resource in new.namelist():data[resource]=new.read(resource)
        meta=json.loads(old.read('fabric.mod.json'))
        meta['version']=meta['version'].replace('+unified.0.1.53.','+unified.0.1.54.')
        meta['custom']['oneclient-unified']['buildVersion']=VERSION
        data['fabric.mod.json']=(json.dumps(meta,indent=2)+'\n').encode()
        data['THIRD-PARTY-SOURCES.txt']=old.read('THIRD-PARTY-SOURCES.txt').replace(b'0.1.53',VERSION.encode())
        target=OUT/f"Badlion-Client-{mc}-{prior['loader']}-{VERSION}.jar"
        temporary=target.with_suffix('.building.tmp')
        with oldpath.open('rb') as raw,zipfile.ZipFile(temporary,'w',zipfile.ZIP_DEFLATED,compresslevel=1) as archive:
            infos=old.infolist()
            for i,info in enumerate(infos):
                if info.filename in data:archive.writestr(info,data[info.filename]);continue
                entry=copy.copy(info);entry.header_offset=archive.fp.tell()
                end=infos[i+1].header_offset if i+1<len(infos) else old.start_dir
                raw.seek(info.header_offset);remaining=end-info.header_offset
                while remaining:
                    chunk=raw.read(min(remaining,4*1024*1024));assert chunk
                    archive.fp.write(chunk);remaining-=len(chunk)
                archive.filelist.append(entry);archive.NameToInfo[entry.filename]=entry;archive.start_dir=archive.fp.tell()
            for name in sorted(set(data)-set(old.namelist())):archive.writestr(name,data[name])
        with zipfile.ZipFile(temporary) as verified:
            assert all(verified.read(n)==v for n,v in data.items())
            assert {i.filename:(i.CRC,i.file_size,i.compress_size) for i in old.infolist() if i.filename not in data}=={i.filename:(i.CRC,i.file_size,i.compress_size) for i in verified.infolist() if i.filename not in data}
            assert not any(n.startswith('badlion/test/') for n in verified.namelist())
        os.replace(temporary,target)
        with target.open('rb') as stream:digest=hashlib.file_digest(stream,'sha256').hexdigest()
        rows.append({'minecraft':mc,'loader':prior['loader'],'artifact':str(target),'sha256':digest,'version':VERSION,'artifactVersion':VERSION,'published':False,'baselineSha256':prior['sha256'],'nativeBytesPreserved':True,'changedEntries':sorted(data)})
        print(f'{mc}: resource pack search candidate built; {len(data)} changed entries',flush=True)
manifest=OUT/'artifacts.json'
if args.minecraft and manifest.exists():rows+=[r for r in json.loads(manifest.read_text()) if r['minecraft']!=args.minecraft]
manifest.write_text(json.dumps(rows,indent=2)+'\n')
