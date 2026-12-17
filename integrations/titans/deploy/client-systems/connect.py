"""Read the live service first; deploy only a package reviewed against this exact snapshot."""
import getpass, hashlib, json, re, stat, time, urllib.request
from pathlib import Path
from uuid import uuid4
import paramiko

ROOT=Path(__file__).resolve().parent
HOST='169.58.79.130'
SOURCE=ROOT.parents[1]/'src/service/cosmetics'
NAMES=sorted([path.name for path in SOURCE.iterdir() if path.is_file() and path.suffix in ('.mjs','.json')]+['Dockerfile','.dockerignore'])

def reviewed_archive(ready, expected, snapshot_id, root=ROOT):
    """A stale readiness file never closes the authenticated connection."""
    digest=ready.get('archiveSha256','')
    if ready.get('snapshotId')!=snapshot_id or ready.get('sources')!=expected or not re.fullmatch('[a-f0-9]{64}',digest):return None
    name=ready.get('archiveFile')
    if name!=f'packages/{digest}.tar.gz':return None
    path=root/name
    try:
        info=path.lstat()
        if not stat.S_ISREG(info.st_mode) or info.st_size>64*1024*1024:return None
        if path.resolve().parent!=(root/'packages').resolve():return None
        return path if hashlib.sha256(path.read_bytes()).hexdigest()==digest else None
    except FileNotFoundError:return None

def read_source(sftp,name):
    target='/opt/adin-cosmetics/'+name
    try: info=sftp.lstat(target)
    except FileNotFoundError: return None
    if not stat.S_ISREG(info.st_mode) or info.st_size>4_000_000: raise RuntimeError('Unexpected live service source: '+name)
    with sftp.open(target,'rb') as stream: value=stream.read(4_000_001)
    if len(value)>4_000_000: raise RuntimeError('Live source exceeds size limit')
    return value

def main():
    ROOT.mkdir(exist_ok=True)
    snapshot_id=uuid4().hex; snapshot=ROOT/'snapshots'/snapshot_id; snapshot.mkdir(parents=True)
    client=paramiko.SSHClient();client.load_host_keys(str(Path.home()/'.ssh/known_hosts'));client.set_missing_host_key_policy(paramiko.RejectPolicy())
    with client:
        password=getpass.getpass('Root-Passwort fuer den Cosmetics-Dienst (nur hier eingeben): ')
        try: client.connect(HOST,username='root',password=password,allow_agent=False,look_for_keys=False,timeout=15,auth_timeout=30)
        finally: password=None
        client.get_transport().set_keepalive(20)
        expected={}
        with client.open_sftp() as sftp:
            for name in NAMES:
                value=read_source(sftp,name);expected[name]=None if value is None else hashlib.sha256(value).hexdigest()
                if value is not None: (snapshot/name).write_bytes(value)
        connected={'snapshotId':snapshot_id,'sources':expected,'snapshot':str(snapshot),'deployed':False}
        (ROOT/'connected.json').write_text(json.dumps(connected,indent=2)+'\n')
        print('Servercode gelesen. Codex vergleicht jetzt die Dateien; noch keine Serveraenderung.',flush=True)
        deadline=time.monotonic()+3600;last_failed=None
        while time.monotonic()<deadline:
            try: ready=json.loads((ROOT/'ready.json').read_text())
            except (FileNotFoundError,json.JSONDecodeError): ready={}
            if ready.get('snapshotId')!=snapshot_id: time.sleep(1);continue
            archive=reviewed_archive(ready,expected,snapshot_id)
            if archive is None:time.sleep(1);continue
            digest=ready['archiveSha256']
            if digest==last_failed: time.sleep(1);continue
            with client.open_sftp() as sftp:
                for name,expected_hash in expected.items():
                    value=read_source(sftp,name);actual=None if value is None else hashlib.sha256(value).hexdigest()
                    if actual!=expected_hash: raise RuntimeError('Live source changed during review; update was not applied')
                remote='/root/badlion-client-systems-'+uuid4().hex;sftp.mkdir(remote,0o700)
                sftp.put(str(archive),remote+'/service.tar.gz');sftp.chmod(remote+'/service.tar.gz',0o600)
            channel=client.get_transport().open_session(timeout=20);channel.set_combine_stderr(True);channel.settimeout(900)
            channel.exec_command(f"cd {remote} && printf '%s  service.tar.gz\\n' {digest} | sha256sum --check && tar -xzf service.tar.gz && bash update.sh")
            with (ROOT/'deploy.log').open('w',encoding='utf-8') as log:
                for line in channel.makefile('rb'):
                    text=line.decode('utf-8',errors='replace').rstrip();log.write(text+'\n');log.flush();print(text,flush=True)
            if channel.recv_exit_status()!=0:
                last_failed=digest
                (ROOT/'attempt-error.json').write_text(json.dumps({'archiveSha256':digest,'error':'Service update failed; rollback was requested. Review deploy.log before preparing another package.'},indent=2)+'\n')
                print('Updateversuch fehlgeschlagen. Die Verbindung bleibt fuer die Fehlerkorrektur offen.',flush=True)
                continue
            with urllib.request.urlopen(f'https://{HOST}/health',timeout=20) as response: health=json.load(response)
            if health.get('version')!=20 or 'clientPolicy' not in health.get('capabilities',[]): raise RuntimeError('Public service verification failed')
            (ROOT/'deployed.json').write_text(json.dumps({'snapshotId':snapshot_id,'archiveSha256':digest,'deployed':True,'health':health},indent=2)+'\n')
            print('READY - Cosmetics-Dienstversion 20 ist erreichbar.',flush=True);return
        raise RuntimeError('Review wait expired; no server changes applied')

if __name__=='__main__':
    try: main()
    except Exception as error:
        (ROOT/'connection-error.json').write_text(json.dumps({'error':str(error),'deployed':False},indent=2)+'\n')
        raise
