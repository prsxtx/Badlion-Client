"""Rebuild the camera compatibility delta without changing other gameplay modules."""
import argparse
import hashlib
import json
import zipfile
from pathlib import Path

parser = argparse.ArgumentParser()
parser.add_argument('--baseline', type=Path, required=True)
parser.add_argument('--classes', type=Path, required=True)
parser.add_argument('--source', type=Path, required=True)
parser.add_argument('--output', type=Path, required=True)
args = parser.parse_args()
name = 'dev/koifih/client/mixin/rich/CameraHooks.class'
compiled = args.classes / name
assert compiled.is_file() and args.source.is_file()
assert '@ModifyReturnValue(method = "calculateFov"' in args.source.read_text(encoding='utf-8')
args.output.parent.mkdir(parents=True, exist_ok=True)
with zipfile.ZipFile(args.baseline) as old, zipfile.ZipFile(args.output, 'w', zipfile.ZIP_DEFLATED) as new:
    metadata = json.loads(old.read('fabric.mod.json'))
    assert metadata['id'] == 'titans_client' and metadata['depends']['minecraft'] == '~26.2'
    metadata['version'] = '1.10.1+gameplay'
    changed = {name: compiled.read_bytes(), 'fabric.mod.json': (json.dumps(metadata, indent=2) + '\n').encode()}
    for entry in old.infolist():
        new.writestr(entry, changed.get(entry.filename, old.read(entry.filename)))
    new.writestr('SOURCE-PATCHES/zoom-compat/CameraHooks.java', args.source.read_bytes())
with zipfile.ZipFile(args.baseline) as old, zipfile.ZipFile(args.output) as new:
    assert all(old.read(n) == new.read(n) for n in old.namelist() if n not in changed)
print(json.dumps({'artifact': str(args.output.resolve()), 'sha256': hashlib.sha256(args.output.read_bytes()).hexdigest(),
                  'changedEntries': list(changed), 'unchangedEntriesVerified': True}))
