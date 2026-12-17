import getpass
import hashlib
import io
import json
from pathlib import Path
import re
import sys
import tarfile
import urllib.request
from uuid import uuid4

import paramiko


ROOT = Path(__file__).resolve().parent
WORKSPACE = ROOT.parents[3]
ORIGIN = 'https://169.58.79.130'


def additions():
    source = WORKSPACE / 'oneclient-unified/build/cape-import-0.1.21/import.json'
    report = json.loads(source.read_text(encoding='utf-8'))
    ids = [entry['id'] for entry in report['capes']]
    assert ids and len(ids) == report['added'] == len(set(ids))
    assert all(re.fullmatch(r'collection/imported_[a-z0-9_]+', id) for id in ids)
    return ids


def package(ids):
    files = {name: (ROOT / name).read_bytes().replace(b'\r\n', b'\n') for name in (
        'check-capes.mjs', 'update.sh', 'rollback.sh',
    )}
    files['additions.json'] = json.dumps(ids, separators=(',', ':')).encode()
    files['sources.sha256'] = ''.join(
        f'{hashlib.sha256(content).hexdigest()}  {name}\n' for name, content in files.items()
    ).encode()
    output = io.BytesIO()
    with tarfile.open(fileobj=output, mode='w:gz') as archive:
        for name, content in files.items():
            member = tarfile.TarInfo(name)
            member.size = len(content)
            member.mode = 0o644
            archive.addfile(member, io.BytesIO(content))
    return output.getvalue()


def public_catalog(ids):
    with urllib.request.urlopen(ORIGIN + '/health', timeout=20) as response:
        health = json.load(response)
    with urllib.request.urlopen(ORIGIN + '/v1/catalog', timeout=20) as response:
        catalog = json.load(response)
    if health['version'] < 18 or 'cosmeticActivity' not in health['capabilities']:
        raise RuntimeError('Unexpected live cosmetics service.')
    return len(catalog['capes']), set(ids).issubset(catalog['capes'])


def deploy(ids):
    count, active = public_catalog(ids)
    if not active:
        package_file = ROOT / 'badlion-cape-catalog.tar.gz'
        payload = package_file.read_bytes()
        digest = hashlib.sha256(payload).hexdigest()
        if digest != (ROOT / 'archive.sha256').read_text().strip():
            raise RuntimeError('The tested cape catalog package changed.')
        with tarfile.open(fileobj=io.BytesIO(payload), mode='r:gz') as archive:
            if json.load(archive.extractfile('additions.json')) != ids:
                raise RuntimeError('The deployment package belongs to a different import.')

        client = paramiko.SSHClient()
        client.load_host_keys(str(Path.home() / '.ssh/known_hosts'))
        client.set_missing_host_key_policy(paramiko.RejectPolicy())
        with client:
            password = getpass.getpass('Root-Passwort fuer deinen vServer: ')
            try:
                client.connect('169.58.79.130', username='root', password=password,
                    allow_agent=False, look_for_keys=False, timeout=15, auth_timeout=30)
            finally:
                password = None
            remote = '/root/badlion-cape-catalog-' + uuid4().hex
            with client.open_sftp() as sftp:
                sftp.mkdir(remote, 0o700)
                sftp.put(str(package_file), remote + '/service.tar.gz')
            channel = client.get_transport().open_session(timeout=20)
            channel.set_combine_stderr(True)
            channel.settimeout(600)
            channel.exec_command(
                f"cd {remote} && printf '%s  service.tar.gz\\n' {digest} | sha256sum --check "
                "&& tar -xzf service.tar.gz && bash update.sh"
            )
            with (ROOT / 'deploy.log').open('w', encoding='utf-8') as log, channel.makefile('rb') as output:
                for line in output:
                    value = line.decode('utf-8', errors='replace').rstrip()
                    log.write(value + '\n')
                    log.flush()
                    print(value, flush=True)
            if channel.recv_exit_status() != 0:
                raise RuntimeError('Server update failed. See deploy.log.')
        count, active = public_catalog(ids)
        if not active:
            raise RuntimeError('The public cosmetics catalog does not yet contain all new capes.')
    receipt = {'newCapes': len(ids), 'totalCapes': count, 'publicHttpsVerified': active}
    (ROOT / 'deployed.json').write_text(json.dumps(receipt, indent=2) + '\n', encoding='utf-8')
    print(f'READY - {len(ids)} new capes verified on the public cosmetics service.')


if __name__ == '__main__':
    try:
        ids = additions()
        if sys.argv[1:] == ['--prepare']:
            payload = package(ids)
            (ROOT / 'badlion-cape-catalog.tar.gz').write_bytes(payload)
            (ROOT / 'archive.sha256').write_text(hashlib.sha256(payload).hexdigest() + '\n', encoding='ascii')
            print(f'Prepared additive update for {len(ids)} capes.')
        else:
            deploy(ids)
    except Exception as error:
        print('Update failed: ' + str(error), file=sys.stderr)
        sys.exit(1)
