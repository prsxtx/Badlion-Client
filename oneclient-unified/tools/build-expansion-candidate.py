"""Build local QA candidates from verified release records and complete native source outputs."""
import argparse, copy, hashlib, json, os, sys, zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser()
parser.add_argument('--minecraft', required=True)
parser.add_argument('--version', choices=['0.1.56-dev', '0.1.56', '0.1.57'], default='0.1.56-dev')
parser.add_argument('--baseline', type=Path, default=ROOT.parent/'docs/titans-port/artifacts-latest.json')
parser.add_argument('--output', type=Path)
parser.add_argument('--report', type=Path)
args = parser.parse_args()
stability = args.version == '0.1.57'
args.output = args.output or Path('D:/Badlion-Builds')/('0.1.57' if stability else 'expansion60-dev')
args.report = args.report or ROOT/'build'/('stability-57' if stability else 'expansion60')/'artifacts.json'
baseline = json.loads(args.baseline.read_text(encoding='utf-8-sig'))
base_version = '0.1.56' if stability else '0.1.55'
assert baseline['buildVersion'] == base_version, 'Review the baseline before moving this candidate forward'
prior = next(row for row in baseline['versions'] if row['minecraft'] == args.minecraft)
old_path = Path(prior['artifact'])
if not old_path.is_absolute(): old_path = args.baseline.resolve().parent/old_path
def digest(path):
    with path.open('rb') as stream: return hashlib.file_digest(stream, 'sha256').hexdigest()
assert digest(old_path) == prior['sha256']
target = next(row for row in json.loads((ROOT/'config/versions.json').read_text()) if row['minecraft'] == args.minecraft)
version = args.version
output = args.output.resolve(); output.mkdir(parents=True, exist_ok=True)
report_path = args.report.resolve()
previous_rows = json.loads(report_path.read_text()) if report_path.exists() else []
current_inputs = []
modules = ['PolyPlus'] if stability else ['PolyPlus', 'PolySprint']
families = tuple('org/polyfrost/polyplus/client/' + name for name in (
    'gui/OverlayScreen', 'network/http/SessionProofBackoff', 'network/http/PolyAuthorization', 'titans/TitansService',
    'social/ChatIdentity'
))
def selected(name, prefix):
    if not name.startswith(prefix) or not name.endswith('.class'): return False
    return not stability or name[:-6].split('$', 1)[0] in families
for module in modules:
    built = json.loads((ROOT/f'build/source-builds-{module}-all.json').read_text())[0]
    assert built['status'] == 'built'
    source = Path(built['artifacts'][args.minecraft][0])
    current_inputs.append({'module': module, 'source': str(source), 'sha256': digest(source)})
    if stability:
        current_inputs[-1]['families'] = list(families)
runtime_path = ROOT/'build/runtime/oneclient-unified-runtime.jar'
shader_class = 'org/polyfrost/polydium/client/perf/SpirvCache.class'
shader = None
if stability and args.minecraft in ('26.2', '26.3'):
    shader = json.loads((ROOT/'build/stability-57/shaders'/args.minecraft/'result.json').read_text())
    assert shader['minecraft'] == args.minecraft and shader['apiUnchanged'] and 'PASS:' in shader['result']
    assert digest(Path(shader['source'])) == shader['sourceSha256']
    assert digest(Path(shader['output'])) == shader['sha256']
    current_inputs.append({'module':'Polydium', 'source':shader['output'], 'sha256':shader['sha256']})
if not stability:
    current_inputs.append({'module': 'runtime', 'source': str(runtime_path), 'sha256': digest(runtime_path)})
previous = next((row for row in previous_rows if row['minecraft'] == args.minecraft), None)
if previous and previous.get('version') == version and previous.get('inputs') == current_inputs and previous.get('baselineSha256') == prior['sha256'] and Path(previous['artifact']).parent.resolve() == output and Path(previous['artifact']).exists() and digest(Path(previous['artifact'])) == previous['sha256']:
    print(f"{args.minecraft}: local candidate already matches all compiled inputs; NOT published", flush=True)
    sys.exit(0)
patch, owned, inputs = {}, set(), []
with zipfile.ZipFile(old_path) as old:
    for module, item in zip(modules, current_inputs):
        prefix = f'org/polyfrost/{module.lower()}/'
        source = Path(item['source']); inputs.append(item)
        with zipfile.ZipFile(source) as native:
            classes = {name: native.read(name) for name in native.namelist() if selected(name, prefix)}
            assert len(classes) > 10
            owned.update(name for name in old.namelist() if selected(name, prefix))
            patch.update(classes)
            if stability:
                assert all(family + '.class' in classes for family in families)
                assert all(family + '.class' in owned for family in families if not family.endswith('SessionProofBackoff'))
                continue
            for name in native.namelist():
                if (name.startswith('mixins.') or name.endswith('.mixins.json')) and name.endswith('.json') and name in old.NameToInfo: patch[name] = native.read(name)
    if shader:
        assert shader_class in old.NameToInfo
        inputs.append(current_inputs[-1])
        patch[shader_class] = Path(shader['output']).read_bytes()
    if not stability:
        inputs.append(current_inputs[-1])
        with zipfile.ZipFile(runtime_path) as native:
            patch.update({name: native.read(name) for name in native.namelist() if name.endswith('.class') or name.startswith('assets/adin/models/lod/')})
    obsolete = owned - set(patch)
    # Equal class records remain byte-for-byte identical, including their original compressed representation.
    patch = {name: data for name, data in patch.items() if name not in old.NameToInfo or old.read(name) != data}
    meta = json.loads(old.read('fabric.mod.json'))
    assert f'+unified.{base_version}.' in meta['version']
    meta['version'] = meta['version'].replace(f'+unified.{base_version}.', f'+unified.{version}.')
    meta['custom']['oneclient-unified']['buildVersion'] = version
    patch['fabric.mod.json'] = (json.dumps(meta, indent=2)+'\n').encode()
    final = output/f"Badlion-Client-{args.minecraft}-{target['loader']}-{version}.jar"
    temporary = final.with_suffix('.tmp')
    with old_path.open('rb') as raw, zipfile.ZipFile(temporary, 'w', zipfile.ZIP_DEFLATED, compresslevel=1) as archive:
        infos = old.infolist()
        for index, info in enumerate(infos):
            if info.filename in obsolete: continue
            if info.filename in patch: archive.writestr(copy.copy(info), patch[info.filename]); continue
            entry = copy.copy(info); entry.header_offset = archive.fp.tell()
            end = infos[index+1].header_offset if index+1 < len(infos) else old.start_dir
            raw.seek(info.header_offset); remaining = end-info.header_offset
            while remaining:
                chunk = raw.read(min(remaining, 4*1024*1024)); assert chunk
                archive.fp.write(chunk); remaining -= len(chunk)
            archive.filelist.append(entry); archive.NameToInfo[entry.filename] = entry; archive.start_dir = archive.fp.tell()
        for name in sorted(set(patch)-set(old.namelist())):
            info = zipfile.ZipInfo(name, (1980, 1, 1, 0, 0, 0)); info.compress_type = zipfile.ZIP_DEFLATED
            archive.writestr(info, patch[name])
    with zipfile.ZipFile(temporary) as verified:
        assert all(verified.read(name) == data for name, data in patch.items())
        assert {info.filename: (info.CRC, info.file_size, info.compress_size) for info in old.infolist() if info.filename not in patch and info.filename not in obsolete} == {info.filename: (info.CRC, info.file_size, info.compress_size) for info in verified.infolist() if info.filename not in patch}
        assert not any(name.startswith('badlion/test/') for name in verified.namelist())
    os.replace(temporary, final)
record = {'minecraft': args.minecraft, 'version': version, 'published': False, 'artifact': str(final), 'sha256': digest(final), 'baselineSha256': prior['sha256'], 'nativeBytesPreserved': True, 'inputs': inputs, 'changedEntries': sorted(patch), 'removedEntries': sorted(obsolete)}
report = report_path; report.parent.mkdir(parents=True, exist_ok=True)
rows = json.loads(report.read_text()) if report.exists() else []
report.write_text(json.dumps([row for row in rows if row['minecraft'] != args.minecraft]+[record], indent=2)+'\n')
print(f"{args.minecraft}: local candidate, {len(patch)} changed entries, unrelated ZIP records preserved; NOT published")
