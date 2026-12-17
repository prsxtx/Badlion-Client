"""Tie native release evidence to compiled sources and the measured world code."""
import hashlib,json,zipfile
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT/'build/expansion60-release'
load=lambda p:json.loads(Path(p).read_text(encoding='utf-8-sig'))
def digest(p):
    with Path(p).open('rb') as f:return hashlib.file_digest(f,'sha256').hexdigest()
def save(name,value):(OUT/name).write_text(json.dumps(value,indent=2)+'\n')

rows=load(OUT/'artifacts.json');assert len(rows)==7
checks=[]
with zipfile.ZipFile(ROOT/'build/runtime/oneclient-unified-runtime.jar') as runtime:
    shared={n:runtime.read(n) for n in runtime.namelist() if n.endswith('.class') or n.startswith('assets/adin/models/lod/')}
    for row in rows:
        assert row['version']=='0.1.56' and digest(row['artifact'])==row['sha256'] and row['nativeBytesPreserved']
        expected=dict(shared)
        for module,prefix in [('PolyPlus','org/polyfrost/polyplus/'),('PolySprint','org/polyfrost/polysprint/')]:
            built=load(ROOT/f'build/source-builds-{module}-all.json')[0];assert built['status']=='built'
            source=Path(built['artifacts'][row['minecraft']][0])
            assert next(i for i in row['inputs'] if i['module']==module)['sha256']==digest(source)
            with zipfile.ZipFile(source) as native:
                expected.update({n:native.read(n) for n in native.namelist() if n.startswith(prefix) and n.endswith('.class')})
        with zipfile.ZipFile(row['artifact']) as final:
            assert all(final.read(n)==data for n,data in expected.items())
            assert not any(n.startswith('badlion/test/') or 'staff-art/' in n for n in final.namelist())
            meta=json.loads(final.read('fabric.mod.json'))
            assert meta['custom']['oneclient-unified']['buildVersion']=='0.1.56'
        checks.append({'minecraft':row['minecraft'],'sha256':row['sha256'],'sourceEntriesChecked':len(expected),'passed':True})
save('source-byte-validation.json',{'passed':True,'versions':checks})

frames=load(ROOT/'build/expansion60/frame-candidate.json');assert frames['passed'] and frames['experimentVersion']==2
row=next(r for r in rows if r['minecraft']==frames['minecraft'])
assert digest(frames['artifact'])==frames['sha256']
with zipfile.ZipFile(frames['artifact']) as measured,zipfile.ZipFile(row['artifact']) as final:
    # The final release adds only the requested WIP label to this Compose page.
    allowed=lambda n:n=='fabric.mod.json' or n.startswith('org/polyfrost/polyplus/client/gui/SupportScreenKt')
    before={n for n in measured.namelist() if not allowed(n)}
    after={n for n in final.namelist() if not allowed(n)}
    assert before==after
    assert all(measured.read(n)==final.read(n) for n in before), 'Frame-tested code/resources changed'
save('frame-byte-validation.json',{'passed':True,'minecraft':row['minecraft'],'measuredSha256':frames['sha256'],'releaseSha256':row['sha256'],'unchangedEntries':len(before),'allowedDifferences':['fabric.mod.json','SupportScreenKt*: Replay work-in-progress label'],'frameReport':'oneclient-unified/build/expansion60/frame-comparison.json'})
print(json.dumps({'sourceVariants':len(checks),'sourceBytesVerified':True,'measuredWorldCodePreserved':True}))
