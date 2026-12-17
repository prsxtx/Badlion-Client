"""Generate and byte-verify the seven public delta sidecars; stage the reviewed rollback."""
import hashlib,importlib.util,json,shutil
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1];OUT=ROOT/'build/expansion60-release'
load=lambda p:json.loads(Path(p).read_text(encoding='utf-8-sig'))
prepared=load(OUT/'prepared.json');assert not prepared['published'] and prepared['clientVersion']=='0.1.56'
baseline=load(ROOT.parent/'docs/titans-port/artifacts-latest.json');assert baseline['buildVersion']=='0.1.55'
spec=importlib.util.spec_from_file_location('client_delta',ROOT/'tools/build-client-delta.py');delta=importlib.util.module_from_spec(spec);spec.loader.exec_module(delta)
records=[]
for row in load(OUT/'artifacts.json'):
    prior=next(r for r in baseline['versions'] if r['minecraft']==row['minecraft'])
    source,target=Path(prior['artifact']),Path(row['artifact'])
    plan=delta.build_plan(source,target);delta.verify_plan(plan,source,target)
    assert plan['targetSha256']==row['sha256'] and plan['sourceSha256']==prior['sha256']
    raw=(json.dumps(plan,separators=(',',':'))+'\n').encode();assert len(raw)<=8*1024*1024 and len(plan['operations'])<=65536
    relative=Path('files')/row['sha256']/(target.name+'.delta.json');destination=Path(prepared['public'])/relative
    if destination.exists():assert destination.read_bytes()==raw
    else:destination.write_bytes(raw)
    reused=sum(op['length'] for op in plan['operations'] if op['kind']=='copy');assert reused>plan['targetSize']//10
    records.append({'minecraft':row['minecraft'],'path':relative.as_posix(),'sha256':hashlib.sha256(raw).hexdigest(),'targetSha256':row['sha256'],'reusedBytes':reused,'downloadBytes':plan['targetSize']-reused,'planBytes':len(raw),'reconstructionVerified':True})
    print(row['minecraft']+': delta reconstructed and hashed exactly',flush=True)
rollback=ROOT/'build/expansion60-release/rollback.json';assert rollback.is_file()
receipt=load(rollback.with_name('rollback.json.receipt.json'));assert receipt['signatureVerified'] and receipt['targets']==7 and receipt['reviewedVersion']=='0.1.55'
raw=rollback.read_bytes();assert hashlib.sha256(raw).hexdigest()==receipt['catalogSha256']
destination=Path(prepared['public'])/'rollback.json'
if destination.exists():assert destination.read_bytes()==raw
else:shutil.copy2(rollback,destination)
(OUT/'extra-assets.json').write_text(json.dumps({'published':False,'deltas':records,'rollback':receipt},indent=2)+'\n')
