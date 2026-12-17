import hashlib
import importlib.util
from pathlib import Path
import shutil
import tarfile

root = Path(__file__).resolve().parent
service = root.parents[3] / 'integrations/titans/src/service/cosmetics'
package, tests = root / 'package', root / 'test'
package.mkdir(exist_ok=True)
tests.mkdir(exist_ok=True)
for name in ['server.mjs', 'cosmetic-activity.mjs']:
    shutil.copyfile(service / name, package / name)
for name in ['cosmetic-activity.test.mjs', 'server.test.mjs']:
    shutil.copyfile(service / 'test' / name, tests / name)
spec = importlib.util.spec_from_file_location('patch_service', root / 'patch_service.py')
patch = importlib.util.module_from_spec(spec)
spec.loader.exec_module(patch)
current = (service / 'server.mjs').read_text(encoding='utf-8')
baseline = current.replace("import { createCosmeticActivity } from './cosmetic-activity.mjs';\n", '')
baseline = baseline.replace("  const cosmeticActivity = createCosmeticActivity({ now, readProfile: id => publicProfile(id, profiles.get(id)) });\n", '')
baseline = baseline.replace('    cosmeticActivity.prune();\n', '').replace('        cosmeticActivity.publish(id);\n', '')
baseline = baseline.replace('version: 18', 'version: 17').replace(", 'cosmeticActivity'", '')
start = baseline.index("      if (request.url === '/v1/cosmetic-activity'")
end = baseline.index("      if (request.url === '/v1/profiles'", start)
baseline = baseline[:start] + baseline[end:]
baseline = baseline.replace("  server.on('close', () => { clearInterval(timer); cosmeticActivity.close(); });", "  server.on('close', () => clearInterval(timer));")
assert patch.patch_server(baseline, current) == current
assert patch.patch_server(baseline + '\n// live custom configuration\n', current) == current + '\n// live custom configuration\n'
assert patch.patch_server(current, current) == current
docker = (service / 'Dockerfile').read_text()
assert 'cosmetic-activity.mjs' in patch.patch_docker(docker.replace('cosmetic-activity.mjs ', ''))
files = [root / name for name in ['patch_service.py', 'update.sh', 'rollback.sh']]
files += sorted(package.glob('*')) + sorted(tests.glob('*.mjs'))
checksums = root / 'sources.sha256'
checksums.write_text(''.join(hashlib.sha256(file.read_bytes()).hexdigest() + '  ' + file.relative_to(root).as_posix() + '\n' for file in files), encoding='ascii')
archive = root / 'badlion-cosmetic-activity.tar.gz'
with tarfile.open(archive, 'w:gz') as target:
    for file in [*files, checksums]:
        info = target.gettarinfo(str(file), arcname=file.relative_to(root).as_posix())
        info.mode = 0o644
        with file.open('rb') as source:
            target.addfile(info, source)
(root / 'archive.sha256').write_text(hashlib.sha256(archive.read_bytes()).hexdigest() + '\n', encoding='ascii')
print('Prepared and checked additive cosmetic activity update.')
