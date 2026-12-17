"""Verify the tested client classes against the final source-build outputs."""
import hashlib,json,zipfile
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT/'build/admin-module-menu'
def load(path):return json.loads(path.read_text(encoding='utf-8-sig'))
rows=load(OUT/'artifacts.json')
build=load(ROOT/'build/source-builds-PolyPlus-all.json')[0]
sprint=load(ROOT/'build/source-builds-PolySprint-all.json')[0]
assert build['status']==sprint['status']=='built'
checks=[]
for row in rows:
    source=next(Path(p) for p in build['artifacts'][row['minecraft']] if Path(p).name.startswith('polyplus-'))
    count=0
    with zipfile.ZipFile(row['artifact']) as jar,zipfile.ZipFile(source) as polyplus:
        for name in row['changedEntries']:
            if not name.endswith('.class'):continue
            if name.startswith('org/badlion/titans/'):
                expected=(OUT/'runtime-classes'/name).read_bytes()
            elif name.startswith('org/polyfrost/polysprint/'):
                source_sprint=next(Path(p) for p in sprint['artifacts'][row['minecraft']] if Path(p).name.startswith('polysprint-'))
                with zipfile.ZipFile(source_sprint) as movement:expected=movement.read(name)
            else:expected=polyplus.read(name)
            assert jar.read(name)==expected,name
            count+=1
        assert not any(n.startswith('badlion/test/') for n in jar.namelist())
    with Path(row['artifact']).open('rb') as f:assert hashlib.file_digest(f,'sha256').hexdigest()==row['sha256']
    checks.append({'minecraft':row['minecraft'],'sha256':row['sha256'],'classesMatchSourceBuild':count,'passed':True})
report={'passed':True,'results':checks}
(OUT/'source-byte-validation.json').write_text(json.dumps(report,indent=2)+'\n')
print(json.dumps(report))
