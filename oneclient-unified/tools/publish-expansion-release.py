"""Publish the exact-hash, native-validated expansion release and corresponding sources."""
import hashlib, json, sys, urllib.request, urllib.parse, time, zipfile, stat
from concurrent.futures import ThreadPoolExecutor, as_completed
from http.client import IncompleteRead
from datetime import datetime, timezone
from pathlib import Path, PurePosixPath

ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT/'build/expansion60-release'
sys.path.insert(0,str(ROOT.parent/'branding/vserver'))
import publish
from bootstrap import upload_connection
sys.path.insert(0,str(ROOT/'build/inspection'))
from esp_sftp_delta import upload_delta

def load(path): return json.loads(Path(path).read_text(encoding='utf-8-sig'))
def digest(path):
    with Path(path).open('rb') as stream:return hashlib.file_digest(stream,'sha256').hexdigest()

prepared=load(OUT/'prepared.json')
validation=load(OUT/'native-validation.json')
matrix=load(OUT/'runtime-matrix.json')
review=load(OUT/'visual-review.json')
source=load(OUT/'source-package-output.log')
assert prepared['clientVersion']=='0.1.56' and prepared['revision']==52 and prepared['signatureVerified']
assert validation['passed'] and validation['isolated'] and validation['audioMuted'] and not validation['authenticated'] and not validation['errors']
assert review['passed'] and load(OUT/'source-byte-validation.json')['passed']
assert matrix['completed'] and matrix['passed'] and len(matrix['results'])==7
assert load(OUT/'frame-byte-validation.json')['passed'], 'Frame-tested world code differs from the release'
for picture in review['images']:assert digest(picture['path'])==picture['sha256']
rows=load(OUT/'artifacts.json');assert len(rows)==7
for row in rows:
    assert row['nativeBytesPreserved'] and digest(row['artifact'])==row['sha256']
    assert any(r['minecraft']==row['minecraft'] and r['sha256']==row['sha256'] and r['passed'] for r in matrix['results'])
assert next(r['sha256'] for r in rows if r['minecraft']==validation['minecraft'])==validation['sha256']
source_file=Path(source['artifact']);assert digest(source_file)==source['sha256']
with zipfile.ZipFile(source_file) as archive:
    manifest=json.loads(archive.read('SOURCE-MANIFEST.json'));assert manifest['clientVersion']=='0.1.56' and manifest['launcherVersion']=='2.9.20'
    for row in manifest['files']:
        assert hashlib.sha256(archive.read(row['path'])).hexdigest()==row['sha256']
        assert digest(ROOT.parent/row['path'])==row['sha256'],row['path']
    assert 'BASELINE-ARTIFACTS-0.1.55.json' in archive.namelist()

active=publish.read_active('mods.json')
old_catalog=load(ROOT.parent/'docs/titans-port/client-0.1.55-release.json')['catalogSha256']
active_hash=hashlib.sha256(active).hexdigest()
assert active_hash in {old_catalog,prepared['catalogSha256']},'Concurrent or unknown live catalog'
identity=Path.home()/'.ssh/badlion-release/badlion_release_ed25519'
source_relative=PurePosixPath('sources',source_file.name)
verified=[]
resumed={}
original_verify=publish.verify_https
original_upload=publish.upload_asset

def verify(relative,expected_digest):
    local=source_file if str(relative)==str(source_relative) else Path(prepared['public']).joinpath(*PurePosixPath(relative).parts)
    previous=resumed.get(str(relative))
    if previous is not None:
        assert previous['sha256']==expected_digest and digest(local)==expected_digest
        print('Retained completed HTTPS check: '+str(relative),flush=True)
    elif local.exists() and local.stat().st_size>16*1024*1024:
        size=local.stat().st_size;chunk=1024*1024
        url='https://169.58.79.130/badlion/'+urllib.parse.quote(str(relative),safe='/')
        def read(start):
            end=min(size-1,start+chunk-1)
            for attempt in range(5):
                try:
                    request=urllib.request.Request(url+'?verify=0.1.56-'+str(start)+'-'+str(attempt),headers={'Range':f'bytes={start}-{end}','Cache-Control':'no-cache','Accept-Encoding':'identity'})
                    deadline=time.monotonic()+60
                    with urllib.request.urlopen(request,timeout=10) as response:
                        assert response.status==206 and response.headers['Content-Range']==f'bytes {start}-{end}/{size}'
                        blocks=[];remaining=end-start+2
                        while remaining:
                            if time.monotonic()>deadline:raise TimeoutError('Range transfer exceeded 60 seconds')
                            block=response.read(min(remaining,128*1024))
                            if not block:break
                            blocks.append(block);remaining-=len(block)
                        data=b''.join(blocks);assert len(data)==end-start+1
                        return data
                except (OSError,TimeoutError,IncompleteRead) as error:
                    print(f'HTTPS range retry {attempt+1}/5 at {start}: {type(error).__name__}',flush=True)
                    if attempt==4:raise
                    time.sleep(attempt+1)
        actual=hashlib.sha256()
        checked=0;next_byte=0;pieces={}
        with ThreadPoolExecutor(max_workers=16) as pool:
            futures={pool.submit(read,start):start for start in range(0,size,chunk)}
            for future in as_completed(futures):
                data=future.result();pieces[futures[future]]=data;checked+=len(data)
                while next_byte in pieces:
                    piece=pieces.pop(next_byte);actual.update(piece);next_byte+=len(piece)
                (OUT/'download-progress.json').write_text(json.dumps({'path':str(relative),'checkedBytes':checked,'totalBytes':size}))
                if checked==size or checked//(64*1024*1024)!=(checked-len(data))//(64*1024*1024):
                    print(f'HTTPS checksum progress: {relative}: {checked/1e6:.0f}/{size/1e6:.0f} MB',flush=True)
        assert next_byte==size and actual.hexdigest()==expected_digest,'Public checksum mismatch: '+str(relative)
    else:original_verify(relative,expected_digest)
    verified.append({'path':str(relative),'sha256':expected_digest,'verification':'full-https-sha256'})
    (OUT/'upload-progress.json').write_text(json.dumps({'verifiedCount':len(verified),'last':str(relative)}))
    print(f'HTTPS verified {len(verified)}/48: {relative}',flush=True)

def upload(sftp,relative,local,expected_digest):
    print('Uploading/checking '+str(relative),flush=True)
    sftp.get_channel().settimeout(120)
    if PurePosixPath(relative).parts[0]=='files' and str(relative).endswith('.jar'):
        row=next(row for row in rows if row['sha256']==expected_digest)
        baseline=load(ROOT.parent/'docs/titans-port/artifacts-latest.json')
        assert baseline['buildVersion']=='0.1.55'
        return upload_delta(sftp,relative,Path(local),row,baseline,OUT)
    try:
        existing=sftp.stat(str(PurePosixPath('/public')/relative))
        assert stat.S_ISREG(existing.st_mode) and existing.st_size==Path(local).stat().st_size
        print('Existing asset; full HTTPS checksum follows: '+str(relative),flush=True)
        return
    except FileNotFoundError:pass
    original_put=sftp.put
    def put_logged(local_path,remote_path,callback=None,confirm=True):
        last=[time.monotonic()]
        def progress(sent,total):
            if callback:callback(sent,total)
            now=time.monotonic()
            if now-last[0]>=15 or sent==total:
                last[0]=now
                print(f'Upload {relative}: {sent/1e6:.0f}/{total/1e6:.0f} MB',flush=True)
        return original_put(local_path,remote_path,callback=progress,confirm=confirm)
    sftp.put=put_logged
    try:return original_upload(sftp,relative,local,expected_digest)
    finally:sftp.put=original_put

publish.upload_asset=upload
publish.verify_https=verify
with upload_connection(identity) as client,client.open_sftp() as sftp:
    upload(sftp,source_relative,source_file,source['sha256'])
verify(source_relative,source['sha256'])
(OUT/'canonical-source-verification.json').write_text(json.dumps({'canonicalUrl':'https://169.58.79.130/badlion/'+str(source_relative),'sha256':source['sha256'],'httpsVerified':True})+'\n')
# Optional launcher resilience assets precede activation of the new mod catalog.
extras=[PurePosixPath('rollback.json')]+[PurePosixPath('files',row['sha256'],Path(row['artifact']).name+'.delta.json') for row in rows]
assert len(extras)==8
with upload_connection(identity) as client,client.open_sftp() as sftp:
    for relative in extras:
        local=Path(prepared['public']).joinpath(*relative.parts)
        assert local.is_file()
        checksum=digest(local);upload(sftp,relative,local,checksum);verify(relative,checksum)
sys.argv=[sys.argv[0],'mods','--public',prepared['public'],'--identity',str(identity)]
publish.main()
assert len(verified)==48
source.update(url='https://169.58.79.130/badlion/'+str(source_relative),httpsVerified=True)
receipt={'clientVersion':'0.1.56','revision':52,'published':True,'signatureVerified':True,
    'catalogSha256':prepared['catalogSha256'],'verifiedAt':datetime.now(timezone.utc).isoformat(),
    'assets':verified,'sourceDistribution':source,'nativeValidation':str(OUT/'native-validation.json'),
    'nativeValidationSha256':digest(OUT/'native-validation.json')}
(OUT/'publication-verification.json').write_text(json.dumps(receipt,indent=2)+'\n')
print(json.dumps({'published':True,'version':'0.1.56','revision':52,'verifiedHttpsFiles':48}),flush=True)

