"""Preserve reviewed evidence/worlds in a streaming ZIP and verify every entry before cleanup."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import zipfile

parser = argparse.ArgumentParser()
parser.add_argument('--plan', type=Path, required=True)
args = parser.parse_args()
plan_bytes = args.plan.read_bytes()
plan = json.loads(plan_bytes)
root = Path(plan['workspace'])
archive_root = Path(plan['archive'])
assert str(archive_root).lower().startswith('d:\\onelauncher-aufbewahrung\\')
rows = [r for r in plan['actions'] if r['action'] == 'archive' and r.get('archiveStorage') == 'zip']
output = archive_root / 'Testwelten-und-Nachweise.zip'
temporary = output.with_suffix('.zip.partial')
state = root / 'oneclient-unified/.cache/maintenance'
receipt = state / 'evidence-archive.json'
progress = state / 'sources-only-progress.json'
archive_root.mkdir(parents=True, exist_ok=True)

def status(phase, count):
    progress.write_text(json.dumps({'phase': phase, 'completed': count, 'total': len(rows)}), encoding='utf-8')
    print(f'{phase}: {count}/{len(rows)}', flush=True)

with zipfile.ZipFile(temporary, 'w', compression=zipfile.ZIP_DEFLATED, compresslevel=1, allowZip64=True) as archive:
    for i, row in enumerate(rows, 1):
        relative = Path(row['path'])
        assert not relative.is_absolute() and '..' not in relative.parts
        source = root / relative
        assert not (source.lstat().st_file_attributes & 0x400), source
        digest = hashlib.sha256()
        with source.open('rb') as original, archive.open(row['path'], 'w', force_zip64=True) as destination:
            while data := original.read(1024 * 1024):
                digest.update(data)
                destination.write(data)
        assert digest.hexdigest() == row['sha256'], f'Input changed: {source}'
        if i % 5000 == 0:
            status('archiving-evidence', i)
    archive.writestr('ARCHIVE-MANIFEST.json', json.dumps({'workspace': str(root), 'files':
        [{'path': r['path'], 'bytes': r['bytes'], 'sha256': r['sha256']} for r in rows]}, ensure_ascii=False))
with zipfile.ZipFile(temporary) as archive:
    for i, row in enumerate(rows, 1):
        with archive.open(row['path']) as stream:
            actual = hashlib.file_digest(stream, 'sha256').hexdigest()
        assert actual == row['sha256'], f'Archive verification failed: {row["path"]}'
        if i % 5000 == 0:
            status('verifying-evidence-archive', i)
with temporary.open('rb') as stream:
    digest = hashlib.file_digest(stream, 'sha256').hexdigest()
os.replace(temporary, output)
result = {'archive': str(output), 'sha256': digest, 'entriesVerified': len(rows), 'passed': True,
          'planSha256': hashlib.sha256(plan_bytes).hexdigest(), 'bytes': output.stat().st_size}
receipt.write_text(json.dumps(result, indent=2) + '\n', encoding='utf-8')
status('evidence-archive-verified', len(rows))
print(json.dumps(result), flush=True)
