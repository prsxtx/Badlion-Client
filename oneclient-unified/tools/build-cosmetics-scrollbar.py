"""Apply native source-built cosmetic scrollbar classes to the verified current client."""
import argparse, copy, hashlib, json, os, re, zipfile
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT/'build/cosmetics-scrollbar'
VERSION='0.1.55'
parser=argparse.ArgumentParser();parser.add_argument('--minecraft');args=parser.parse_args()
baseline=json.loads((ROOT.parent/'docs/titans-port/artifacts-latest.json').read_text(encoding='utf-8-sig'))
assert baseline['buildVersion']=='0.1.54'
targets={v['minecraft']:v for v in json.loads((ROOT/'config/versions.json').read_text())}
prefix='org/polyfrost/polyplus/client/gui/wardrobe/TitansCosmeticGridKt'
destination=Path('D:/Badlion-Builds')/VERSION;destination.mkdir(parents=True,exist_ok=True)
OUT.mkdir(parents=True,exist_ok=True)
rows=[]
for prior in baseline['versions']:
    mc=prior['minecraft']
    if args.minecraft and mc!=args.minecraft:continue
    target=targets[mc];source=target['sourceVersion'];oldpath=Path(prior['artifact'])
    with oldpath.open('rb') as stream:assert hashlib.file_digest(stream,'sha256').hexdigest()==prior['sha256']
    production=ROOT/'modules/PolyPlus/versions'/f"{source}-{target['loader']}"/'build/libs'/f'polyplus-1.4.6+{source}.jar'
    with zipfile.ZipFile(oldpath) as old,zipfile.ZipFile(production) as native:
        patch={n:native.read(n) for n in native.namelist() if n.startswith(prefix) and n.endswith('.class')}
        assert prefix+'.class' in patch
        assert b'Scroll cosmetics' in patch[prefix+'.class']
        obsolete={n for n in old.namelist() if n.startswith(prefix) and n.endswith('.class')}-set(patch)
        metadata=json.loads(old.read('fabric.mod.json'))
        metadata['version']=re.sub(r'\+unified\.0\.1\.5[34]\.',f'+unified.{VERSION}.',metadata['version'])
        metadata['custom']['oneclient-unified']['buildVersion']=VERSION
        patch['fabric.mod.json']=(json.dumps(metadata,indent=2)+'\n').encode()
        patch['THIRD-PARTY-SOURCES.txt']=re.sub(rb'0\.1\.5[34]',VERSION.encode(),old.read('THIRD-PARTY-SOURCES.txt'))
        final=destination/f"Badlion-Client-{mc}-{target['loader']}-{VERSION}.jar";temporary=final.with_suffix('.tmp')
        with oldpath.open('rb') as raw,zipfile.ZipFile(temporary,'w',zipfile.ZIP_DEFLATED,compresslevel=1) as archive:
            infos=old.infolist()
            for i,info in enumerate(infos):
                if info.filename in obsolete:continue
                if info.filename in patch:archive.writestr(info,patch[info.filename]);continue
                entry=copy.copy(info);entry.header_offset=archive.fp.tell()
                end=infos[i+1].header_offset if i+1<len(infos) else old.start_dir
                raw.seek(info.header_offset);remaining=end-info.header_offset
                while remaining:
                    chunk=raw.read(min(remaining,4*1024*1024));assert chunk
                    archive.fp.write(chunk);remaining-=len(chunk)
                archive.filelist.append(entry);archive.NameToInfo[entry.filename]=entry;archive.start_dir=archive.fp.tell()
            for name in sorted(set(patch)-set(old.namelist())):archive.writestr(name,patch[name])
        with zipfile.ZipFile(temporary) as verified:
            assert all(verified.read(n)==data for n,data in patch.items())
            assert {i.filename:(i.CRC,i.file_size,i.compress_size) for i in old.infolist() if i.filename not in patch and i.filename not in obsolete}=={i.filename:(i.CRC,i.file_size,i.compress_size) for i in verified.infolist() if i.filename not in patch}
            assert not any(n.startswith('badlion/test/') for n in verified.namelist())
        os.replace(temporary,final)
        with final.open('rb') as stream:digest=hashlib.file_digest(stream,'sha256').hexdigest()
        rows.append({'minecraft':mc,'loader':target['loader'],'artifact':str(final),'sha256':digest,'version':VERSION,'artifactVersion':VERSION,'published':False,'baselineSha256':prior['sha256'],'nativeBytesPreserved':True,'nativeSource':str(production),'changedEntries':sorted(patch),'removedEntries':sorted(obsolete)})
        print(f'{mc}: source-built cosmetic scrollbar; all unrelated ZIP records preserved',flush=True)
manifest=OUT/'artifacts.json'
if args.minecraft and manifest.exists():rows+=[r for r in json.loads(manifest.read_text()) if r['minecraft']!=args.minecraft]
manifest.write_text(json.dumps(rows,indent=2)+'\n',encoding='utf-8')
