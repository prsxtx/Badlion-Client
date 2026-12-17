"""One hidden password prompt; the existing host-key-checked, rendering-service-only update flow.

Only the reviewed source archive is uploaded. No user data, secrets, certificates or bot files are read.
"""
import argparse
import getpass
import hashlib
import json
import os
from pathlib import Path
import re
import sys
import time
import urllib.request
import paramiko

HOST = '169.58.79.130'
REMOTE = '/root/titans-free-cosmetics-20261111'

def digest(value):
    return hashlib.sha256(value.replace(b'\r\n', b'\n')).hexdigest()

def atomic(path, value):
    temporary = path.with_suffix('.tmp')
    temporary.write_text(json.dumps(value), encoding='utf-8')
    temporary.replace(path)

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--archive', required=True)
    parser.add_argument('--status-dir', required=True)
    args = parser.parse_args()
    archive = Path(args.archive).resolve()
    status_dir = Path(args.status_dir).resolve()
    if archive.name != 'titans-free-cosmetics-20261111.tar.gz' or not archive.is_file():
        raise ValueError('Unexpected free-cosmetics archive')
    manifest = json.loads((archive.parent/'package'/'manifest.json').read_text(encoding='utf-8'))
    expected_hash = (archive.parent/'archive.sha256').read_text(encoding='ascii').split()[0]
    if hashlib.sha256(archive.read_bytes()).hexdigest() != expected_hash:
        raise ValueError('Archive checksum mismatch')
    status_dir.mkdir(parents=True, exist_ok=True)
    status_file = status_dir/'status.json'
    atomic(status_file, {'state':'password_required'})
    print('Badlion / Titans: geprueftes Cosmetics-Update auf Dienstversion 14.')
    print('Genau eine verdeckte Passworteingabe. Diagnose, Sicherung, Upload und Installation folgen automatisch.')
    print('Nur hier eingeben. Das Passwort erscheint nicht im Chat und wird nicht gespeichert.')
    password = getpass.getpass('Root-Passwort: ')
    client = paramiko.SSHClient()
    client.load_host_keys(str(Path.home()/'.ssh/known_hosts'))
    client.set_missing_host_key_policy(paramiko.RejectPolicy())
    try:
        try:
            client.connect(HOST, username='root', password=password, look_for_keys=False, allow_agent=False,
                           timeout=15, auth_timeout=30, banner_timeout=15)
        finally:
            password = None
        client.get_transport().set_keepalive(20)
        atomic(status_file, {'state':'connected'})
        with client.open_sftp() as sftp:
            for name in ['server.mjs', 'premium.mjs']:
                with sftp.open('/opt/adin-cosmetics/'+name, 'rb') as source:
                    value = source.read(1_048_577)
                if len(value)>1_048_576 or digest(value) not in manifest['files'][name].values():
                    raise ValueError('Live service differs from the reviewed baseline; no files changed')
            sftp.put(str(archive), REMOTE+'.tar.gz')
        command = 'mkdir -p '+REMOTE+' && tar -xzf '+REMOTE+'.tar.gz -C '+REMOTE+' && bash '+REMOTE+'/update.sh'
        stdin, stdout, stderr = client.exec_command(command, timeout=300, get_pty=False)
        stdin.close(); channel = stdout.channel; output = bytearray(); deadline = time.monotonic()+600
        while not channel.exit_status_ready() or channel.recv_ready() or channel.recv_stderr_ready():
            if time.monotonic()>deadline:
                raise TimeoutError('Update timed out; inspect the recorded backup before retrying')
            for stream, ready in [(channel.recv, channel.recv_ready), (channel.recv_stderr, channel.recv_stderr_ready)]:
                if ready():
                    chunk=stream(8192);output.extend(chunk)
                    if len(output)>1_000_000:
                        raise ValueError('Update output limit reached')
                    print(chunk.decode('utf-8', errors='replace'), end='', flush=True)
            time.sleep(.05)
        code=channel.recv_exit_status()
        (status_dir/'update.log').write_bytes(output)
        if code:
            raise RuntimeError('Update or automatic rollback returned exit code '+str(code))
        with urllib.request.urlopen('https://169.58.79.130/health', timeout=10) as response:
            health=json.load(response)
        if health.get('version')!=14 or 'freeCosmetics' not in health.get('capabilities', []):
            raise RuntimeError('Public HTTPS verification failed; inspect the recorded backup')
        rollback=re.search(r'Rollback: bash (/root/titans-before-free-cosmetics-[0-9-]+/rollback.sh)', output.decode('utf-8',errors='replace'))
        atomic(status_file, {'state':'ready','serviceVersion':14,'httpsVerified':True,
                            'rollback':rollback.group(1) if rollback else None,'archiveSha256':expected_hash})
        print('\nREADY - Dienstversion 14 ist per HTTPS bestaetigt. Nutzer, Ränge und Bot-Konfiguration wurden bewahrt.')
    except Exception as error:
        atomic(status_file, {'state':'failed','error':str(error)})
        print('\nUpdate beendet: '+str(error))
        return 1
    finally:
        client.close()
    return 0

if __name__=='__main__':
    try:
        sys.exit(main())
    except Exception as error:
        print('Vorbereitung fehlgeschlagen: '+str(error))
        sys.exit(1)
