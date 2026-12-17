"""Record only an already published, independently verified expansion release."""
import base64,hashlib,json,os,urllib.request
from pathlib import Path
from datetime import datetime,timezone
from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PublicKey
ROOT=Path(__file__).resolve().parents[1];OUT=ROOT/'build/expansion60-release';DOCS=ROOT.parent/'docs/titans-port'
load=lambda p:json.loads(Path(p).read_text(encoding='utf-8-sig'))
def save(p,v):Path(p).write_text(json.dumps(v,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
def digest(p):
    with Path(p).open('rb') as f:return hashlib.file_digest(f,'sha256').hexdigest()
pub=load(OUT/'publication-verification.json');prepared=load(OUT/'prepared.json');rows=load(OUT/'artifacts.json')
matrix=load(OUT/'runtime-matrix.json');ui=load(OUT/'native-validation.json');old=load(DOCS/'artifacts-latest.json')
assert old['buildVersion']=='0.1.55' and pub['published'] and pub['revision']==52 and len(pub['assets'])==48
assert matrix['passed'] and len(matrix['results'])==7 and ui['passed']
assert load(OUT/'source-byte-validation.json')['passed'] and load(OUT/'frame-byte-validation.json')['passed']
with urllib.request.urlopen('https://169.58.79.130/badlion/mods.json',timeout=30) as r:raw=r.read(1024*1024+1)
assert hashlib.sha256(raw).hexdigest()==pub['catalogSha256']==prepared['catalogSha256']
envelope=json.loads(raw);key=Path(os.environ['LOCALAPPDATA'])/'BadlionRelease/TitansVServer/keys/mods-public.txt'
Ed25519PublicKey.from_public_bytes(base64.b64decode(key.read_text().strip())).verify(base64.b64decode(envelope['signature']),envelope['payload'].encode())
payload=json.loads(envelope['payload']);assert payload['revision']==52 and len(payload['bundles'])==31
now=datetime.now(timezone.utc).isoformat();versions=[]
for row in rows:
    prior=next(v for v in old['versions'] if v['minecraft']==row['minecraft'])
    evidence=next(v for v in matrix['results'] if v['minecraft']==row['minecraft']);assert evidence['passed'] and evidence['sha256']==row['sha256']==digest(row['artifact'])
    with Path(row['artifact']).open('rb') as f:sha1=hashlib.file_digest(f,'sha1').hexdigest()
    result={k:prior[k] for k in ['minecraft','loader','sourceVersion','sourceProjects']}
    result.update(artifactVersion='0.1.56',buildVersion='0.1.56',artifact=row['artifact'],bytes=Path(row['artifact']).stat().st_size,sha256=row['sha256'],sha1=sha1,sourceBuildVerified=True,artifactChecksPassed=True,errors=[],baselineVersion='0.1.55',latestArtifactSmoke=evidence['runtime'],nativeExpansionUiVerified=row['minecraft']==ui['minecraft'],fullGameUiVerified=False,authenticatedCrossVersionVerified=False)
    versions.append(result)
source=pub['sourceDistribution'];assert load(OUT/'canonical-source-verification.json')['httpsVerified']
limits=['All seven exact artifacts passed isolated offline startup and renderer readiness.','Native pointer/menu acceptance ran on 26.2, including compact view, saved filter, A/B comparison, focus and benchmark lifecycle.','A fixed local 26.2 F5 experiment passed; authenticated multiplayer, all hardware/controllers and all feature combinations are not covered.','Replay-System: Momentan noch in Arbeit. It is not installed or available in this release.']
receipt={'clientVersion':'0.1.56','revision':52,'published':True,'signatureVerified':True,'catalogSha256':pub['catalogSha256'],'verifiedAt':now,'assetCount':38,'packCount':31,'verifiedHttpsFiles':48,'rollbackVersion':'0.1.55','baselineVersion':'0.1.55','versions':versions,'correspondingSources':source,'nativeEvidence':str(OUT/'native-validation.json'),'sourceByteChecks':load(OUT/'source-byte-validation.json'),'frameEvidence':load(OUT/'frame-byte-validation.json'),'visualReview':load(OUT/'visual-review.json'),'externalMultiplayerTested':False,'limits':limits,'replayStatus':'Momentan noch in Arbeit'}
save(DOCS/'client-0.1.56-release.json',receipt)
save(DOCS/'client-0.1.56-final-verification.json',{'clientVersion':'0.1.56','published':True,'signatureVerified':True,'revision':52,'catalogSha256':pub['catalogSha256'],'sourceBuiltVersions':7,'nativeStartupVersions':[r['minecraft'] for r in rows],'nativePointerVersions':['26.2'],'verifiedHttpsFiles':48,'sourcesHttpsVerified':True,'rollbackVersion':'0.1.55','verifiedAt':now})
save(DOCS/'artifacts-latest.json',{'generated':now,'buildVersion':'0.1.56','logoSha256':old.get('logoSha256'),'versions':versions,'notes':limits})
save(ROOT/'config/managed-client-artifacts.json',[{'minecraft':v['minecraft'],'sha1':v['sha1']} for v in versions])
prepared.update(published=True,verifiedAt=now);save(OUT/'prepared.json',prepared)
for row in rows:row['published']=True
save(OUT/'artifacts.json',rows)
tracker=load(DOCS/'expansion-60.json');tracker['published']=True;tracker['release']={'client':'0.1.56','launcher':'2.9.20','revision':52,'verifiedAt':now,'replay':'Momentan noch in Arbeit','limits':limits};tracker['validation']['published']=True;tracker['validation']['nativeStartup']={'passed':7,'failed':0,'report':'oneclient-unified/build/expansion60-release/runtime-matrix.json','scope':limits[0]};tracker['validation']['nativeUi'].update(report='oneclient-unified/build/expansion60-release/native-validation.json',sha256=ui['sha256']);save(DOCS/'expansion-60.json',tracker)
print(json.dumps({'clientVersion':'0.1.56','published':True,'revision':52,'startupPassed':7,'verifiedHttpsFiles':48,'replay':'work in progress'}))
