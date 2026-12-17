"""Verify the seven local clients against their isolated in-world results and the approved baseline."""
import hashlib
import json
import re
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
QA = ROOT / 'build/stability-57'
DOCS = ROOT.parent / 'docs/titans-port'


def load(file):
    return json.loads(file.read_text(encoding='utf-8-sig'))


def require(ok, message):
    if not ok:
        raise ValueError(message)


def verify(row, base, linkage):
    mc = row['minecraft']
    test = load(QA / f'test-{mc}.json')
    file = Path(row['artifact'])
    with file.open('rb') as stream:
        sha = hashlib.file_digest(stream, 'sha256').hexdigest()
    require(row['version'] == '0.1.57' and not row['published'] and sha == test['sha256'] == row['sha256'], f'{mc} client changed since test')
    require(row['baselineSha256'] == base['sha256'], f'{mc} baseline changed')
    require(test['minecraft'] == mc and not test['baseline'] and test['passed'] and test.get('offline') and
            test['worldLoaded'] and test['isolated'] and not test['authenticated'] and not test['errors'] and
            test['menus'] == ['SocialOverlayScreen', 'AccountSwitcherScreen'], f'{mc} incomplete regression run')
    if mc in ('1.8.9', '26.2'):
        prior = load(QA / f'baseline-{mc}.json')
        require(prior['reproduced'] and prior['worldLoaded'] and prior['sha256'] == base['sha256'], f'{mc} missing baseline')
    checked = re.search(r'^' + re.escape(file.name) + r' classes=(\d+) configFields=(\d+) missing=0$', linkage, re.M)
    require(checked and int(checked[2]) > 0, f'{mc} configuration linkage not verified')
    with zipfile.ZipFile(file) as jar:
        require(len(jar.infolist()) == len(jar.NameToInfo), f'{mc} duplicate entries')
        require(sum(n.endswith('.class') for n in jar.namelist()) == int(checked[1]), f'{mc} linkage class count mismatch')
        meta = json.loads(jar.read('fabric.mod.json'))
        require(meta['custom']['oneclient-unified']['buildVersion'] == row['version'] and
                '+unified.0.1.57.' in meta['version'], f'{mc} wrong metadata')
        require(not any(n.startswith('badlion/test/') for n in jar.namelist()), f'{mc} test probe packaged')
        require(b'delegationAccount' in jar.read('org/polyfrost/polyplus/client/social/ChatIdentity.class'), f'{mc} chat fix missing')
        require('org/polyfrost/polyplus/client/network/http/SessionProofBackoff.class' in jar.NameToInfo, f'{mc} retry limit missing')
        if mc in ('26.2', '26.3'):
            shader = load(QA / 'shaders' / mc / 'result.json')
            actual = hashlib.sha256(jar.read('org/polyfrost/polydium/client/perf/SpirvCache.class')).hexdigest()
            require(actual == shader['sha256'] and shader['apiUnchanged'] and 'PASS:' in shader['result'], f'{mc} wrong shader cache')
        bad = jar.testzip()
        require(bad is None, f'{mc} corrupt entry {bad}')
    print(f'{mc} OK {sha}', flush=True)
    return dict(minecraft=mc, file=file.name, sha256=sha, baselineSha256=base['sha256'], crcVerified=True,
                classes=int(checked[1]), configReferences=int(checked[2]), menus=test['menus'],
                worldLoaded=True, localCosmeticsAndOfflineChat=True, shaderCacheStress=mc in ('26.2', '26.3'))


def main():
    rows = load(QA / 'artifacts.json')
    baseline = load(DOCS / 'artifacts-latest.json')
    versions = {r['minecraft'] for r in load(ROOT / 'config/versions.json')}
    bases = {r['minecraft']: r for r in baseline['versions']}
    require(baseline['buildVersion'] == '0.1.56' and len(rows) == len(versions) == 7 and
            versions == set(bases) == {r['minecraft'] for r in rows}, 'Incomplete build matrix')
    linkage = (QA / 'linkage.log').read_text(encoding='utf-8-sig')
    verified = [verify(r, bases[r['minecraft']], linkage) for r in rows]
    report = dict(buildVersion='0.1.57', baseline='0.1.56', published=False, versions=verified,
                  scope='Isolated local worlds. No live multiplayer, authenticated account switching or FPS benchmark.')
    (QA / 'verification.json').write_text(json.dumps(report, indent=2) + '\n', encoding='utf-8')


if __name__ == '__main__':
    main()
