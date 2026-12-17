"""Match the tested delta to source builds and preserve all unrelated ZIP entries."""
import hashlib,json,zipfile
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1];OUT=ROOT/'build/resourcepack-search'
def load(path):return json.loads(path.read_text(encoding='utf-8-sig'))
rows=load(OUT/'artifacts.json');build=load(ROOT/'build/source-builds-PolyPlus-all.json')[0]
baseline=load(ROOT.parent/'docs/titans-port/artifacts-latest.json');assert baseline['buildVersion']=='0.1.53'
assert build['status']=='built'
checks=[]
for row in rows:
    source=next(Path(p) for p in build['artifacts'][row['minecraft']] if Path(p).name.startswith('polyplus-'))
    old=next(Path(r['artifact']) for r in baseline['versions'] if r['minecraft']==row['minecraft'])
    with zipfile.ZipFile(row['artifact']) as jar,zipfile.ZipFile(source) as compiled,zipfile.ZipFile(old) as prior:
        changed=set(row['changedEntries']);classes=[n for n in changed if n.endswith('.class')]
        assert all(jar.read(n)==compiled.read(n) for n in classes)
        assert bool(classes)==(row['minecraft'] in {'1.8.9','1.21.1'})
        preserved=0
        for entry in prior.infolist():
            if entry.filename in changed:continue
            after=jar.getinfo(entry.filename)
            assert (entry.CRC,entry.file_size,entry.compress_size)==(after.CRC,after.file_size,after.compress_size)
            preserved+=1
        assert not any(n.startswith('badlion/test/') for n in jar.namelist())
    with Path(row['artifact']).open('rb') as f:assert hashlib.file_digest(f,'sha256').hexdigest()==row['sha256']
    checks.append({'minecraft':row['minecraft'],'sha256':row['sha256'],'classesMatchSourceBuild':len(classes),'unchangedZipEntriesPreserved':preserved,'passed':True})
report={'passed':True,'results':checks};(OUT/'source-byte-validation.json').write_text(json.dumps(report,indent=2)+'\n')
print(json.dumps(report))
