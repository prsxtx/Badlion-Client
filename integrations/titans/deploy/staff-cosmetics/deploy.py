import getpass
import hashlib
import json
from pathlib import Path
import sys
import time
import stat
import urllib.error
import urllib.request
from uuid import uuid4
import paramiko

ROOT=Path(__file__).resolve().parent
HOST='169.58.79.130'
SOURCES=['server.mjs','Dockerfile','package.json','package-lock.json','catalog.json','ranks.mjs','friends.mjs','sprays.mjs','configs.mjs','community.mjs','holograms.mjs','premium.mjs','private-sync.mjs','launcher-social.mjs','cosmetic-activity.mjs','config-schema.json','config-templates.json','seasonal.mjs','seasonal.json','.dockerignore']

def source(sftp,name):
    path='/opt/adin-cosmetics/'+name
    try: info=sftp.lstat(path)
    except FileNotFoundError:
        if name=='.dockerignore':return None
        raise
    if not stat.S_ISREG(info.st_mode) or info.st_size>4_000_000:
        raise RuntimeError('Unexpected live service source: '+name)
    with sftp.open(path,'rb')as file:
        data=file.read(4_000_001)
    if len(data)>4_000_000:raise RuntimeError('Live source exceeds budget')
    return data

def run():
    archive=ROOT/'badlion-staff-cosmetics.tar.gz'
    digest=(ROOT/'archive.sha256').read_text().strip()
    if hashlib.sha256(archive.read_bytes()).hexdigest()!=digest:
        raise RuntimeError('The reviewed service package changed.')
    client=paramiko.SSHClient()
    client.load_host_keys(str(Path.home()/'.ssh/known_hosts'))
    client.set_missing_host_key_policy(paramiko.RejectPolicy())
    with client:
        password=getpass.getpass('Root-Passwort fuer deinen vServer (nur in diesem Fenster): ')
        try:
            client.connect(HOST,username='root',password=password,allow_agent=False,look_for_keys=False,timeout=15,auth_timeout=30)
        finally:
            password=None
        client.get_transport().set_keepalive(20)
        snapshot_id=uuid4().hex
        snapshot=ROOT/'live-baseline'
        snapshot.mkdir(exist_ok=True)
        hashes={}
        with client.open_sftp()as sftp:
            for name in SOURCES:
                data=source(sftp,name)
                if data is not None:
                    (snapshot/name).write_bytes(data)
                    hashes[name]=hashlib.sha256(data).hexdigest()
        (ROOT/'connected.json').write_text(json.dumps({'snapshotId':snapshot_id,'sources':hashes},indent=2)+'\n',encoding='utf-8')
        print('Servercode eingelesen. Codex prueft jetzt die Anpassung; diese Verbindung bleibt offen.',flush=True)
        deadline=time.monotonic()+1800
        while True:
            try: ready=json.loads((ROOT/'ready.json').read_text(encoding='utf-8'))
            except (FileNotFoundError,json.JSONDecodeError): ready={}
            if ready.get('snapshotId')==snapshot_id:
                digest=ready['archiveSha256']
                if ready.get('sources')!=hashes or hashlib.sha256(archive.read_bytes()).hexdigest()!=digest:
                    raise RuntimeError('Reviewed snapshot or package changed.')
                with client.open_sftp()as sftp:
                    for name,expected in hashes.items():
                        data=source(sftp,name)
                        if data is None or hashlib.sha256(data).hexdigest()!=expected:
                            raise RuntimeError('Live service changed during review; no update applied.')
                break
            if time.monotonic()>deadline:raise RuntimeError('Review wait expired; no server changes applied.')
            time.sleep(1)
        remote='/root/badlion-staff-cosmetics-'+uuid4().hex
        with client.open_sftp()as sftp:
            sftp.mkdir(remote,0o700)
            sftp.put(str(archive),remote+'/service.tar.gz')
            sftp.chmod(remote+'/service.tar.gz',0o600)
        channel=client.get_transport().open_session(timeout=20)
        channel.set_combine_stderr(True);channel.settimeout(600)
        channel.exec_command(f"cd {remote} && printf '%s  service.tar.gz\\n' {digest} | sha256sum --check && tar -xzf service.tar.gz && bash update.sh")
        with(ROOT/'deploy.log').open('w',encoding='utf-8')as log:
            with channel.makefile('rb')as output:
                for line in output:
                    value=line.decode('utf-8',errors='replace').rstrip()
                    log.write(value+'\n');log.flush();print(value,flush=True)
        if channel.recv_exit_status()!=0:
            raise RuntimeError('Server update failed; inspect deploy.log. The prior service image is retained.')
    with urllib.request.urlopen(f'https://{HOST}/health',timeout=20)as response:
        health=json.load(response)
    if health.get('version')!=19 or 'staffCosmetics'not in health.get('capabilities',[]):
        raise RuntimeError('The private cosmetic service is not publicly reachable yet.')
    request=urllib.request.Request(f'https://{HOST}/v1/staff-cosmetics',data=b'{"action":"catalog"}',headers={'Content-Type':'application/json'})
    try:
        urllib.request.urlopen(request,timeout=20)
        raise RuntimeError('Unauthenticated private catalog access unexpectedly succeeded.')
    except urllib.error.HTTPError as denied:
        if denied.code!=401 or denied.headers.get('Cache-Control')!='no-store':raise
    result={'serviceVersion':19,'staffCosmetics':True,'archiveSha256':digest,'health':health,'unauthenticatedDenied':True,'assetCount':208}
    (ROOT/'deployed.json').write_text(json.dumps(result,indent=2)+'\n',encoding='utf-8')
    print('READY - Private Cape-/Schildsammlung laeuft auf deinem vServer.')

if __name__=='__main__':
    try:run()
    except Exception as error:
        print('Update failed: '+str(error),file=sys.stderr);sys.exit(1)
