"""Install only the four reviewed role-policy sources, with exact live hashes."""
import hashlib
import json
import os
from pathlib import Path
import sys

root, package = map(lambda p: Path(p).resolve(), sys.argv[1:3])
assert root == Path('/opt/adin-cosmetics') and (root / '.adin-cosmetics-managed').is_file()
manifest = json.loads((package / 'manifest.json').read_text())
assert set(manifest) == {'ranks.mjs', 'premium.mjs', 'holograms.mjs', 'staff-cosmetics.mjs'}
for name, hashes in manifest.items():
    target, candidate = root / name, package / name
    assert not target.is_symlink() and not candidate.is_symlink()
    assert hashlib.sha256(target.read_bytes()).hexdigest() == hashes['before'], f'Live source changed: {name}'
    assert hashlib.sha256(candidate.read_bytes()).hexdigest() == hashes['after'], f'Candidate differs: {name}'
if '--apply' in sys.argv:
    for name in manifest:
        target = root / name
        temporary = target.with_name(target.name + '.owner-20261123.tmp')
        assert not temporary.exists()
        with temporary.open('xb') as stream:
            stream.write((package / name).read_bytes())
        os.chmod(temporary, target.stat().st_mode & 0o777)
        os.chown(temporary, target.stat().st_uid, target.stat().st_gid)
        temporary.replace(target)
print('Four reviewed role-policy sources ' + ('installed.' if '--apply' in sys.argv else 'verified.'))
