"""Guarded role-policy deployment; test with synthetic, in-memory accounts."""
import base64
import hashlib
import importlib.util
import json
from pathlib import Path
import shlex
import sys
import time
import uuid

sys.stdout.reconfigure(encoding='utf-8')
WORK = Path(__file__).resolve().parent
PACKAGE = WORK / 'package'
spec = importlib.util.spec_from_file_location('prior_deploy', WORK.parent / 'discord-ranks-20261123/deploy.py')
previous = importlib.util.module_from_spec(spec)
spec.loader.exec_module(previous)

def test_script(candidate):
    files = {name:base64.b64encode((WORK / name).read_bytes()).decode() for name in ('verify_roles.mjs','verify_http.mjs')}
    if candidate:
        files.update({name:base64.b64encode((PACKAGE / name).read_bytes()).decode()
                      for name in json.loads((PACKAGE / 'manifest.json').read_text())})
    return """
import {mkdtemp,copyFile,symlink,writeFile,rm} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {spawnSync} from 'node:child_process';
const directory=await mkdtemp(join(tmpdir(),'badlion-owner-preflight-'));
try {
  const sources=['server.mjs','private-sync.mjs','premium.mjs','holograms.mjs','ranks.mjs','friends.mjs','sprays.mjs','configs.mjs','community.mjs','config-schema.json','config-templates.json','catalog.json','seasonal.mjs','seasonal.json','launcher-social.mjs','cosmetic-activity.mjs','staff-cosmetics.mjs'];
  for(const name of sources)await copyFile('/app/'+name,join(directory,name));
  await symlink('/app/node_modules',join(directory,'node_modules'));
  const files=FILES;
  for(const [name,content] of Object.entries(files))await writeFile(join(directory,name),Buffer.from(content,'base64'));
  for(const name of ['verify_roles.mjs','verify_http.mjs']) {
    const result=spawnSync(process.execPath,[join(directory,name)],{encoding:'utf8',timeout:45000});
    process.stdout.write(result.stdout??'');process.stderr.write(result.stderr??'');
    if(result.error||result.status!==0)throw new Error('Isolated role fixture failed: '+name);
  }
} finally {await rm(directory,{recursive:true,force:true});}
""".replace('FILES',json.dumps(files))

def main():
    candidate = test_script(True)
    (PACKAGE / 'candidate-test.mjs').write_text(test_script(False),encoding='utf-8')
    for name in ('install.py','update.sh','verify_roles.mjs','verify_http.mjs'):
        (PACKAGE / name).write_bytes((WORK / name).read_bytes())
    prefix = "cd /opt/adin-cosmetics && docker compose -p adin-cosmetics --profile '*' exec -T cosmetics node --input-type=module"
    with previous.connect() as client:
        print(previous.command(client,prefix,script=candidate,timeout=90),flush=True)
        if sys.argv[1]=='check':
            return
        assert sys.argv[1]=='deploy'
        remote='/root/badlion-rank-owner-20261123-'+uuid.uuid4().hex[:12]
        manifest=json.loads((PACKAGE / 'manifest.json').read_text())
        with client.open_sftp() as sftp:
            sftp.mkdir(remote,mode=0o700)
            for path in PACKAGE.iterdir():
                if path.is_file():sftp.put(str(path),remote+'/'+path.name)
        (WORK / 'remote-job.json').write_text(json.dumps({'directory':remote})+'\n')
        print(previous.command(client,'bash '+shlex.quote(remote+'/update.sh'),timeout=480),flush=True)
        with client.open_sftp() as sftp:
            for name,hashes in manifest.items():
                with sftp.open('/opt/adin-cosmetics/'+name,'rb') as source:
                    assert hashlib.sha256(source.read()).hexdigest()==hashes['after'],name
        print(previous.command(client,"docker inspect adin-cosmetics-cosmetics-1 --format '{{.State.Status}} {{.State.Health.Status}}'; docker inspect adin-cosmetics-rank-bot-1 --format '{{.State.Status}} {{.RestartCount}}'"),flush=True)
        (WORK / 'deployed.json').write_text(json.dumps({
            'deployed':True,'sourceFiles':manifest,'rankCount':11,'ownerInheritsAdmin':True,
            'isolatedHttpChecksPassed':True,'remoteBackup':remote+'/before.tar.gz',
            'checkedAt':time.strftime('%Y-%m-%dT%H:%M:%SZ',time.gmtime()),
        },indent=2)+'\n')

if __name__=='__main__':main()
