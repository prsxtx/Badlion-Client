"""Inventory a source/cache workspace cleanup. This planner never moves or deletes files."""
import collections
import datetime
import hashlib
import json
import os
from pathlib import Path
import stat

ROOT = Path(__file__).resolve().parents[1]
CLIENT = ROOT / 'oneclient-unified'
STATE = CLIENT / '.cache/maintenance'
STATE.mkdir(parents=True, exist_ok=True)
STAMP = datetime.datetime.now().strftime('%Y%m%d-%H%M%S')
ARCHIVE = Path('D:/OneLauncher-Aufbewahrung') / STAMP
SOURCE = {'.java', '.kt', '.kts', '.py', '.ps1', '.mjs', '.js', '.ts', '.tsx', '.rs', '.c', '.h', '.cpp',
          '.sh', '.bat', '.gradle', '.toml', '.html', '.css', '.glsl', '.vert', '.frag', '.fsh', '.vsh', '.sql'}
OUTPUT = {'.class', '.jar', '.dll', '.so', '.dylib', '.o', '.obj', '.exe', '.pdb', '.jfr', '.hprof', '.pyc'}
CACHE_DIRS = {'.cache', '.gradle', '.kotlin', 'node_modules', '.git'}
actions = []
kept = []
dependencies = []
releases = []
generated_dirs = []
versions = json.loads((CLIENT / 'config/versions.json').read_text(encoding='utf-8-sig'))
latest = json.loads((ROOT / 'docs/titans-port/artifacts-latest.json').read_text(encoding='utf-8-sig'))
current = latest['buildVersion']
receipt = json.loads((ROOT / f'docs/titans-port/client-{current}-release.json').read_text(encoding='utf-8-sig'))
rollback = receipt['rollbackVersion']
layout_file = STATE / 'sources-only-layout.json'
previous_layout = json.loads(layout_file.read_text(encoding='utf-8-sig')) if layout_file.exists() else {}

def sha(path):
    with path.open('rb') as stream:
        return hashlib.file_digest(stream, 'sha256').hexdigest()

def relative(path):
    path = path.resolve()
    assert path.is_relative_to(ROOT) and path != ROOT, path
    return path.relative_to(ROOT).as_posix()

def record(path, action, reason, destination=None, tree=False):
    row = {'path': relative(path), 'action': action, 'reason': reason, 'tree': tree}
    if not tree:
        row['bytes'] = path.stat().st_size
        if action in {'archive', 'cache'}:
            row['sha256'] = sha(path)
    if destination:
        row['destination'] = str(destination)
    actions.append(row)

for v in [current, rollback]:
    r = json.loads((ROOT / f'docs/titans-port/client-{v}-release.json').read_text(encoding='utf-8-sig'))
    assert r['signatureVerified'] and len(r['versions']) == len(versions)
    for row in r['versions']:
        artifact_version = row.get('artifactVersion', v)
        path = CLIENT / 'dist' / f"Badlion-Client-{row['minecraft']}-{row['loader']}-{artifact_version}.jar"
        already_archived = False
        if not path.exists():
            recorded = Path(row['artifact']) if row.get('artifact') else None
            if recorded is not None and recorded.is_file():
                path = recorded
            else:
                prior = next((p for p in previous_layout.get('releases', []) if p['minecraft'] == row['minecraft']
                              and p['sha256'] == row['sha256']), None)
                assert prior, f'No verified retained artifact: {path}'
                path = Path(prior['archive'])
            already_archived = True
        assert sha(path) == row['sha256'], path
        releases.append({'version': v, 'minecraft': row['minecraft'], 'source': str(path),
                         'archive': str(path if already_archived else ARCHIVE / relative(path)), 'sha256': row['sha256']})
protected_releases = {Path(r['source']).resolve() for r in releases}

# Native test dependencies are cache inputs; preserve the verified baseline mods and native libraries.
cache_transfers = {}
fixtures = []
for version in versions:
    mc = version['minecraft']
    instance = CLIENT / 'build/runtime-tests' / mc
    launch = json.loads((instance / 'launch.json').read_text(encoding='utf-8-sig'))
    cp = launch['args'][launch['args'].index('-cp') + 1].split(os.pathsep)
    dependencies.extend(cp)
    assert all(Path(p).is_file() for p in cp)
    fixture_path = CLIENT / f'build/logs/cosmetic-qa-{mc}-0.1.14.json'
    fixture = json.loads(fixture_path.read_text(encoding='utf-8-sig'))
    fixture_root = Path(fixture['runDirectory'])
    cache_fixture = CLIENT / '.cache/runtime-test-inputs' / mc / 'baseline'
    fixtures.append({'metadata': relative(fixture_path), 'original': str(fixture_root), 'cache': str(cache_fixture)})
    for start, destination in [(fixture_root / 'mods', cache_fixture / 'mods'),
                               (fixture_root / 'config', cache_fixture / 'config'),
                               (instance / 'mods', CLIENT / '.cache/runtime-test-inputs' / mc / 'mods'),
                               (instance / 'natives', CLIENT / '.cache/runtime-test-inputs' / mc / 'natives'),
                               (instance / 'native-runtime', CLIENT / '.cache/runtime-test-inputs' / mc / 'native-runtime')]:
        if not start.exists():
            continue
        for directory, ds, names in os.walk(start):
            for name in names:
                path = Path(directory) / name
                if path.suffix == '.jar' and (name.startswith('Badlion-Client-') or name in
                    {'badlion-client.jar', 'oneclient-unified-test.jar', 'cosmetic-probe.jar'}):
                    continue
                cache_transfers[path.resolve()] = destination / path.relative_to(start)

# Caches and source directories are never traversed as disposable project outputs.
for base in [CLIENT / 'modules', CLIENT / 'runtime', ROOT / 'packages']:
    for directory, ds, names in os.walk(base):
        ds[:] = [d for d in ds if d not in CACHE_DIRS and d not in {'src', 'test', 'resources'}]
        if 'build' in ds:
            generated_dirs.append(Path(directory) / 'build')
            ds.remove('build')
for directory in generated_dirs:
    record(directory, 'delete', 'Regenerable module compiler output', tree=True)
if (ROOT / 'target').exists():
    record(ROOT / 'target', 'delete', 'Regenerable Rust compiler output', tree=True)

preserved_metadata = {CLIENT / 'build/runtime-tests' / v['minecraft'] / 'launch.json' for v in versions}
preserved_metadata |= {ROOT / f['metadata'] for f in fixtures}
for top in [CLIENT / 'build', CLIENT / 'dist', ROOT / 'build']:
    if not top.exists():
        continue
    for directory, ds, names in os.walk(top):
        d = Path(directory)
        rel = d.relative_to(top)
        # These are Python dependency environments, retained as caches at their established paths.
        if top == CLIENT / 'build' and rel.parts and rel.parts[0] in {'titans-ssh', 'font-tools'}:
            ds[:] = []
            continue
        for child in list(ds):
            p = d / child
            info = p.stat(follow_symlinks=False)
            assert not (getattr(info, 'st_file_attributes', 0) & 0x400), p
            if child in {'smartsearch-db', '.fabric', '__pycache__'} or (child == 'sounds' and 'oneconfig' in p.parts):
                record(p, 'delete', 'Disposable test search/loader/audio cache', tree=True)
                ds.remove(child)
        for name in names:
            p = d / name
            if p.resolve() in cache_transfers:
                record(p, 'cache', 'Runtime test dependency', cache_transfers[p.resolve()])
            elif p in preserved_metadata or p.suffix.lower() in SOURCE:
                kept.append({'path': relative(p), 'sha256': sha(p), 'bytes': p.stat().st_size})
            elif p.resolve() in protected_releases or 'staff-cosmetics' in p.parts or name.endswith(('-sources.jar', '-sources.zip')):
                record(p, 'archive', 'Verified release, source archive or cape collection', ARCHIVE / relative(p))
            elif p.suffix.lower() in OUTPUT or name.endswith(('.building.tmp', '.tmp')):
                record(p, 'delete', 'Regenerable binary or test artifact')
            else:
                record(p, 'archive', 'World, report, image, config or other retained evidence', ARCHIVE / relative(p))

# Account for trees without following reparse points. Refuse uncertain targets.
for row in actions:
    if not row['tree']:
        continue
    size = 0
    for directory, ds, names in os.walk(ROOT / row['path']):
        for name in ds + names:
            p = Path(directory) / name
            info = p.stat(follow_symlinks=False)
            assert not (getattr(info, 'st_file_attributes', 0) & 0x400), p
            if stat.S_ISREG(info.st_mode):
                size += info.st_size
    row['bytes'] = size

# Hash all original sources, configs and resources outside the explicitly selected output roots.
source_guards = []
excluded = {p.resolve() for p in generated_dirs} | {CLIENT / 'build', CLIENT / 'dist', ROOT / 'build', ROOT / 'target'}
for directory, ds, names in os.walk(ROOT):
    ds[:] = [d for d in ds if d not in CACHE_DIRS and (Path(directory) / d).resolve() not in excluded]
    for name in names:
        p = Path(directory) / name
        if p.is_file():
            source_guards.append({'path': relative(p), 'sha256': sha(p), 'bytes': p.stat().st_size})

totals = collections.Counter()
counts = collections.Counter()
for row in actions:
    totals[row['action']] += row['bytes']
    counts[row['action']] += 1
plan = {'workspace': str(ROOT), 'archive': str(ARCHIVE), 'createdAt': datetime.datetime.now().astimezone().isoformat(),
        'currentVersion': current, 'rollbackVersion': rollback, 'actions': actions, 'keptBuildSources': kept,
        'sourceGuards': source_guards, 'runtimeClasspath': sorted(set(dependencies)), 'fixtures': fixtures,
        'releases': releases, 'totals': dict(totals), 'counts': dict(counts)}
destination = STATE / f'sources-only-plan-{STAMP}.json'
destination.write_text(json.dumps(plan, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
(STATE / 'pending-plan.txt').write_text(str(destination), encoding='utf-8')
print(json.dumps({'plan': str(destination), 'archive': str(ARCHIVE), 'GB': {k: round(v/1e9, 3) for k,v in totals.items()},
                  'counts': dict(counts), 'sourceGuards': len(source_guards), 'buildSourcesKept': len(kept),
                  'runtimeDependencies': len(set(dependencies))}), flush=True)
