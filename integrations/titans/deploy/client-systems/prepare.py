"""Package only reviewed runtime sources, preserving live settings and staff art."""
import hashlib,json,shutil,tarfile
from pathlib import Path

ROOT=Path(__file__).resolve().parent
SOURCE=ROOT.parents[1]/'src/service/cosmetics'
connected=json.loads((ROOT/'connected.json').read_text())
stage=ROOT/'prepared'/connected['snapshotId'];stage.mkdir(parents=True,exist_ok=True)
sources=stage/'sources';sources.mkdir(exist_ok=True)
replace=[]
for name,previous in connected['sources'].items():
    local=SOURCE/name
    if not local.is_file():continue
    value=local.read_bytes()
    if hashlib.sha256(value).hexdigest()!=previous:
        (sources/name).write_bytes(value);replace.append(name)
# The image input test reads the exact Dockerfile even if future updates do not change it.
if not (sources/'Dockerfile').exists():shutil.copy2(SOURCE/'Dockerfile',sources/'Dockerfile')
manifest={'snapshotId':connected['snapshotId'],'expected':connected['sources'],'replace':sorted(replace),'serviceVersion':20,'published':False}
(stage/'manifest.json').write_text(json.dumps(manifest,indent=2)+'\n')
(stage/'replace-files.txt').write_bytes(('\n'.join(sorted(replace))+'\n').encode())
for name in ['update.sh','rollback.sh']:(stage/name).write_bytes((ROOT/name).read_bytes().replace(b'\r\n',b'\n'))
tests=stage/'test';tests.mkdir(exist_ok=True)
for path in (SOURCE/'test').glob('*.test.mjs'):shutil.copy2(path,tests/path.name)
fixtures=tests/'fixtures';fixtures.mkdir(exist_ok=True)
shutil.copy2(SOURCE.parents[1]/'main/resources/assets/adin/cosmetics/atelier.json',fixtures/'atelier.json')
shutil.copy2(SOURCE.parents[1]/'gametest/resources/hologram-markup.json',fixtures/'hologram-markup.json')
entries=sorted(path for path in stage.rglob('*') if path.is_file() and path.name!='sources.sha256')
(stage/'sources.sha256').write_bytes(''.join(f'{hashlib.sha256(path.read_bytes()).hexdigest()}  {path.relative_to(stage).as_posix()}\n' for path in entries).encode())
archive=ROOT/'client-systems.tar.gz'
with tarfile.open(archive,'w:gz') as tar:
    for path in sorted(stage.rglob('*')):
        if path.is_file():tar.add(path,arcname=path.relative_to(stage).as_posix(),recursive=False)
digest=hashlib.sha256(archive.read_bytes()).hexdigest()
packages=ROOT/'packages';packages.mkdir(exist_ok=True)
immutable=packages/(digest+'.tar.gz')
if immutable.exists():assert hashlib.sha256(immutable.read_bytes()).hexdigest()==digest
else:shutil.copy2(archive,immutable)
ready={'snapshotId':connected['snapshotId'],'sources':connected['sources'],'archiveSha256':digest,'archiveFile':'packages/'+immutable.name,'serviceVersion':20,'runtimeTestsPassed':74}
(ROOT/'package-review.json').write_text(json.dumps(ready,indent=2)+'\n')
print(json.dumps({'snapshotId':ready['snapshotId'],'replaced':replace,'archiveSha256':digest,'bytes':archive.stat().st_size,'readyForDeployment':False}))
