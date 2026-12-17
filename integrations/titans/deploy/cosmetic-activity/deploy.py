import getpass
import hashlib
import json
from pathlib import Path
import sys
import urllib.request
from uuid import uuid4
import paramiko

ROOT = Path(__file__).resolve().parent
HOST = '169.58.79.130'


def run():
    archive = ROOT / 'badlion-cosmetic-activity.tar.gz'
    digest = (ROOT / 'archive.sha256').read_text().strip()
    if hashlib.sha256(archive.read_bytes()).hexdigest() != digest:
        raise RuntimeError('The reviewed service package changed.')
    client = paramiko.SSHClient()
    client.load_host_keys(str(Path.home() / '.ssh/known_hosts'))
    client.set_missing_host_key_policy(paramiko.RejectPolicy())
    with client:
        password = getpass.getpass('Root-Passwort fuer deinen vServer: ')
        try:
            client.connect(HOST, username='root', password=password, allow_agent=False, look_for_keys=False, timeout=15, auth_timeout=30)
        finally:
            password = None
        remote = '/root/badlion-cosmetic-activity-' + uuid4().hex
        with client.open_sftp() as sftp:
            sftp.mkdir(remote, 0o700)
            sftp.put(str(archive), remote + '/service.tar.gz')
        channel = client.get_transport().open_session(timeout=20)
        channel.set_combine_stderr(True)
        channel.settimeout(600)
        channel.exec_command(f"cd {remote} && printf '%s  service.tar.gz\\n' {digest} | sha256sum --check && tar -xzf service.tar.gz && bash update.sh")
        with (ROOT / 'deploy.log').open('w', encoding='utf-8') as log:
            with channel.makefile('rb') as output:
                for line in output:
                    value = line.decode('utf-8', errors='replace').rstrip()
                    log.write(value + '\n'); log.flush(); print(value, flush=True)
        if channel.recv_exit_status() != 0:
            raise RuntimeError('Server update failed; inspect deploy.log. The previous image is retained for rollback.')
    with urllib.request.urlopen(f'https://{HOST}/health', timeout=20) as response:
        health = json.load(response)
    if health.get('version') != 18 or 'cosmeticActivity' not in health.get('capabilities', []):
        raise RuntimeError('The cosmetic activity service is not publicly reachable yet.')
    result = {'serviceVersion': 18, 'cosmeticActivity': True, 'archiveSha256': digest, 'health': health}
    (ROOT / 'deployed.json').write_text(json.dumps(result, indent=2) + '\n', encoding='utf-8')
    print('READY - Badlion cosmetic activity is running on your vServer.')


if __name__ == '__main__':
    try:
        run()
    except Exception as error:
        print('Update failed: ' + str(error), file=sys.stderr)
        sys.exit(1)
