"""Build the ESP state-isolation hotfix on the verified 0.1.49 release bytes."""
import argparse, copy, hashlib, json, os, zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'build/esp-crash'
VERSION = '0.1.50'
parser = argparse.ArgumentParser()
parser.add_argument('--minecraft')
parser.add_argument('--baseline', type=Path, default=ROOT.parent / 'docs/titans-port/artifacts-latest.json')
args = parser.parse_args()
baseline = json.loads(args.baseline.read_text())
assert baseline['buildVersion'] == '0.1.49'
report = ROOT / f"build/source-builds-PolyPlus-{args.minecraft or 'all'}.json"
build = next(row for row in json.loads(report.read_text()) if row['name'] == 'PolyPlus')
assert build['status'] == 'built'
OUT.mkdir(exist_ok=True)
native = 'org/polyfrost/polyplus/client/admin/visual/NativeVisualRenderer.class'
rows = []
for prior in baseline['versions']:
    mc = prior['minecraft']
    if args.minecraft and mc != args.minecraft:
        continue
    oldpath = Path(prior['artifact'])
    with oldpath.open('rb') as stream:
        assert hashlib.file_digest(stream, 'sha256').hexdigest() == prior['sha256']
    production = [Path(p) for p in build['artifacts'][mc] if Path(p).name.startswith('polyplus-')]
    assert len(production) == 1
    with zipfile.ZipFile(oldpath) as old, zipfile.ZipFile(production[0]) as new:
        data = {native: new.read(native)}
        if mc == '1.8.9':
            legacy_gl = 'org/polyfrost/polyplus/client/admin/visual/VisualGl.class'
            data[legacy_gl] = new.read(legacy_gl)
        assert data[native] != old.read(native), f'No native state fix for {mc}'
        descriptor = json.loads(old.read('fabric.mod.json'))
        descriptor['version'] = descriptor['version'].replace('+unified.0.1.49.', f'+unified.{VERSION}.')
        descriptor['custom']['oneclient-unified']['buildVersion'] = VERSION
        data['fabric.mod.json'] = (json.dumps(descriptor, indent=2) + '\n').encode()
        data['THIRD-PARTY-SOURCES.txt'] = old.read('THIRD-PARTY-SOURCES.txt').replace(b'0.1.49', VERSION.encode())
        target = OUT / f"Badlion-Client-{mc}-{prior['loader']}-{VERSION}.jar"
        temporary = target.with_suffix('.building.tmp')
        with oldpath.open('rb') as raw, zipfile.ZipFile(temporary, 'w', zipfile.ZIP_DEFLATED, compresslevel=1) as archive:
            infos = old.infolist()
            for index, info in enumerate(infos):
                if info.filename in data:
                    archive.writestr(info, data[info.filename])
                    continue
                entry = copy.copy(info)
                entry.header_offset = archive.fp.tell()
                end = infos[index + 1].header_offset if index + 1 < len(infos) else old.start_dir
                raw.seek(info.header_offset)
                remaining = end - info.header_offset
                while remaining:
                    chunk = raw.read(min(remaining, 4 * 1024 * 1024))
                    assert chunk
                    archive.fp.write(chunk)
                    remaining -= len(chunk)
                archive.filelist.append(entry)
                archive.NameToInfo[entry.filename] = entry
                archive.start_dir = archive.fp.tell()
        with zipfile.ZipFile(temporary) as verified:
            assert all(verified.read(name) == value for name, value in data.items())
            before = {i.filename: (i.CRC, i.file_size, i.compress_size) for i in old.infolist() if i.filename not in data}
            after = {i.filename: (i.CRC, i.file_size, i.compress_size) for i in verified.infolist() if i.filename not in data}
            assert before == after
            assert not any(name.startswith('badlion/test/') for name in verified.namelist())
        os.replace(temporary, target)
        with target.open('rb') as stream:
            digest = hashlib.file_digest(stream, 'sha256').hexdigest()
        rows.append({'minecraft': mc, 'loader': prior['loader'], 'artifact': str(target), 'sha256': digest,
                     'version': VERSION, 'published': False, 'baselineSha256': prior['sha256'],
                     'changedEntries': sorted(data), 'nativeBytesPreserved': True})
        print(f'{mc}: ESP state hotfix built; {len(data)-2} renderer classes changed', flush=True)
manifest = OUT / 'artifacts.json'
if args.minecraft and manifest.exists():
    rows += [row for row in json.loads(manifest.read_text()) if row['minecraft'] != args.minecraft]
manifest.write_text(json.dumps(rows, indent=2) + '\n')
