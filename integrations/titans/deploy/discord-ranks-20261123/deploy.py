"""Host-key checked, minimal rank deployment with source guard and image rollback."""
import base64
import hashlib
import json
from pathlib import Path
import shlex
import sys
import time
import uuid

import paramiko

sys.stdout.reconfigure(encoding='utf-8')

WORK = Path(__file__).resolve().parent
ROOT = WORK.parents[3]
ADIN = Path('C:/Users/TX/Desktop/adin-0.1/src/service/cosmetics')
PACKAGE = WORK / 'package'


def connect():
    client = paramiko.SSHClient()
    client.load_host_keys(str(Path.home() / '.ssh/known_hosts'))
    client.set_missing_host_key_policy(paramiko.RejectPolicy())
    client.connect('169.58.79.130', username='root',
                   key_filename=str(Path.home() / '.ssh/titans-deploy/titans_vserver_ed25519'),
                   look_for_keys=False, allow_agent=False, timeout=15)
    client.get_transport().set_keepalive(20)
    return client


def command(client, text, *, script=None, timeout=300):
    stdin, stdout, stderr = client.exec_command(text, timeout=timeout)
    if script is not None:
        stdin.write(script)
        stdin.flush()
    stdin.channel.shutdown_write()
    channel = stdout.channel
    output = bytearray()
    deadline = time.monotonic() + timeout
    while not channel.exit_status_ready() or channel.recv_ready() or channel.recv_stderr_ready():
        for read, ready in ((channel.recv, channel.recv_ready), (channel.recv_stderr, channel.recv_stderr_ready)):
            if ready():
                output.extend(read(8192))
        if len(output) > 1_000_000 or time.monotonic() > deadline:
            raise RuntimeError('Remote step exceeded its output or time bound')
        time.sleep(.05)
    text = output.decode('utf-8', errors='replace')
    if channel.recv_exit_status() != 0:
        print(text, flush=True)
        raise RuntimeError('Remote step failed')
    return text


def prepare():
    (PACKAGE / 'discord').mkdir(parents=True, exist_ok=True)
    rank_source = (WORK / 'live-baseline/ranks.mjs').read_text()
    before = "export const RANKS = Object.freeze(['user', 'insider', 'mod', 'srmod', 'admin', 'twitch', 'youtube']);"
    after = "export const RANKS = Object.freeze(['user', 'insider', 'mod', 'srmod', 'admin', 'twitch', 'youtube', 'beta', 'vip', 'insiderplus', 'owner']);"
    assert rank_source.count(before) == 1
    (PACKAGE / 'ranks.mjs').write_text(rank_source.replace(before, after), encoding='utf-8')
    (PACKAGE / 'discord/rank_command.py').write_bytes((ADIN / 'discord/rank_command.py').read_bytes())
    manifest = {}
    for name in ('ranks.mjs', 'discord/rank_command.py'):
        manifest[name] = {
            'before': hashlib.sha256((WORK / 'live-baseline' / name).read_bytes()).hexdigest(),
            'after': hashlib.sha256((PACKAGE / name).read_bytes()).hexdigest(),
        }
    (PACKAGE / 'manifest.json').write_text(json.dumps(manifest, indent=2) + '\n')
    for name in ('install.py', 'update.sh'):
        (PACKAGE / name).write_bytes((WORK / name).read_bytes())


def preflight(client):
    prefix = "cd /opt/adin-cosmetics && docker compose -p adin-cosmetics --profile '*' exec -T "
    source = (PACKAGE / 'discord/rank_command.py').read_text(encoding='utf-8')
    test = (WORK / 'test_bot.py').read_text(encoding='utf-8')
    script = "import sys, types\nmodule=types.ModuleType('rank_command')\nsys.modules['rank_command']=module\n"
    script += f"exec(compile({source!r}, 'rank_command.py', 'exec'), module.__dict__)\n"
    script += test
    print(command(client, prefix + 'rank-bot python -', script=script), flush=True)
    rank_source = base64.b64encode((PACKAGE / 'ranks.mjs').read_bytes()).decode()
    test = (ROOT / 'integrations/titans/src/service/cosmetics/test/ranks.test.mjs').read_text()
    test = test.replace("from '../ranks.mjs'", f"from 'data:text/javascript;base64,{rank_source}'")
    print(command(client, prefix + 'cosmetics node --input-type=module', script=test), flush=True)
    before = command(client, prefix + 'rank-bot python -', script=(WORK / 'verify_discord.py').read_text())
    record = json.loads(before.strip().splitlines()[-1])
    (WORK / 'discord-before.json').write_text(json.dumps(record, indent=2) + '\n')
    print('Before deployment: registered /rang choices=' + str(len(record['rankChoices'])), flush=True)


def main():
    prepare()
    with connect() as client:
        if sys.argv[1] == 'check':
            preflight(client)
            return
        assert sys.argv[1] == 'deploy'
        assert (WORK / 'discord-before.json').is_file()
        remote = '/root/badlion-discord-ranks-20261123-' + uuid.uuid4().hex[:12]
        with client.open_sftp() as sftp:
            sftp.mkdir(remote, mode=0o700)
            sftp.mkdir(remote + '/discord', mode=0o700)
            for path in PACKAGE.rglob('*'):
                if path.is_file():
                    sftp.put(str(path), remote + '/' + path.relative_to(PACKAGE).as_posix())
        (WORK / 'remote-job.json').write_text(json.dumps({'directory': remote}) + '\n')
        print(command(client, 'bash ' + shlex.quote(remote + '/update.sh'), timeout=480), flush=True)
        script = "import sys\nsys.argv.append('--after')\n" + (WORK / 'verify_discord.py').read_text()
        after = command(client, "cd /opt/adin-cosmetics && docker compose -p adin-cosmetics --profile '*' exec -T rank-bot python -", script=script)
        record = json.loads(after.strip().splitlines()[-1])
        before = json.loads((WORK / 'discord-before.json').read_text())
        assert all(record['commands'].get(name) == identity for name, identity in before['commands'].items())
        (WORK / 'discord-after.json').write_text(json.dumps(record, indent=2) + '\n')
        print('DISCORD_LIVE_PASS eleven rank choices; existing commands and IDs preserved.', flush=True)
        status = command(client, "docker inspect adin-cosmetics-cosmetics-1 --format '{{.State.Status}} {{.State.Health.Status}}'; docker inspect adin-cosmetics-rank-bot-1 --format '{{.State.Status}} {{.RestartCount}}'")
        print(status, flush=True)
        (WORK / 'deployed.json').write_text(json.dumps({
            'deployed': True, 'sourceFiles': json.loads((PACKAGE / 'manifest.json').read_text()),
            'rankCount': len(record['rankChoices']), 'label': record['rankChoices']['insiderplus'],
            'commandsPreserved': True, 'remoteBackup': remote + '/before.tar.gz',
            'checkedAt': time.strftime('%Y-%m-%dT%H:%M:%SZ', time.gmtime()),
        }, indent=2) + '\n')


if __name__ == '__main__':
    main()
