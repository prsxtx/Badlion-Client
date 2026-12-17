import fs from 'node:fs';
import path from 'node:path';
import { digest } from '../account-state/install.mjs';

const repository = path.resolve(import.meta.dirname, '../../../..');
const previous = path.resolve(import.meta.dirname, '../account-state');
const output = path.join(import.meta.dirname, 'package');
fs.mkdirSync(output, { recursive: true });

const files = {};
for (const name of ['server.mjs', 'premium.mjs']) {
  const baseline = fs.readFileSync(path.join(previous, 'package', name), 'utf8');
  const updated = fs.readFileSync(path.join(repository, 'integrations/titans/src/service/cosmetics', name), 'utf8');
  files[name] = { before: digest(baseline), after: digest(updated) };
  fs.writeFileSync(path.join(output, name), updated.replaceAll('\r\n', '\n'));
}
fs.writeFileSync(path.join(output, 'manifest.json'), JSON.stringify({ version: 14, files }, null, 2) + '\n');

function updateTemplate(source) {
  return source.replaceAll('account-state', 'free-cosmetics').replaceAll('Account-state', 'Free-cosmetics')
    .replaceAll('Account-Rang-Update', 'Cosmetics-Update').replaceAll('Account-state/authentication/profile/privacy', 'Cosmetics/authentication/profile/privacy')
    .replaceAll('Account-state hashes', 'Cosmetics hashes').replaceAll('Account-state update', 'Cosmetics update')
    .replaceAll('Dienstversion 13', 'Dienstversion 14').replaceAll('v13', 'v14')
    .replaceAll('version!==13', 'version!==14').replaceAll('version:13', 'version:14')
    .replaceAll('version: 13', 'version: 14').replaceAll("!=13", "!=14")
    .replaceAll("'serviceVersion':13", "'serviceVersion':14")
    .replaceAll('20261110', '20261111');
}

for (const name of ['install.mjs', 'update.sh', 'rollback.sh']) {
  fs.writeFileSync(path.join(output, name), updateTemplate(fs.readFileSync(path.join(previous, name), 'utf8')));
}
const verification = updateTemplate(fs.readFileSync(path.join(previous, 'verify.mjs'), 'utf8'))
  .replace("console.log('Isolated", `const look={cape:'collection/titans_royal',wings:'titans_royal',hologram:'&aFree cosmetics',premium:{edition:'royal',charm:'comet',hologramEffect:'rainbow'}};
 const saved=await request('/v1/profile',look,verified.body.token,'PUT');assert.equal(saved.status,200);
 const publicLook=(await request('/v1/profiles',{uuids:[id]})).body.profiles[id];
 assert.equal(publicLook.cape,look.cape);assert.equal(publicLook.wings,look.wings);assert.equal(publicLook.hologram,look.hologram);assert.equal(publicLook.premium.edition,'royal');assert.equal(publicLook.premium.charm,'comet');
 const health=await request('/health',undefined,undefined,'GET');assert.equal(health.body.version,14);assert(health.body.capabilities.includes('freeCosmetics'));
 console.log('Isolated`);
fs.writeFileSync(path.join(output, 'verify.mjs'), verification);
fs.writeFileSync(path.join(import.meta.dirname, 'ssh_once.py'),
  updateTemplate(fs.readFileSync(path.join(previous, 'ssh_once.py'), 'utf8'))
    .replace("'accountState' not in health.get('capabilities', [])", "'freeCosmetics' not in health.get('capabilities', [])"));
fs.writeFileSync(path.join(import.meta.dirname, 'open-terminal.ps1'),
  updateTemplate(fs.readFileSync(path.join(previous, 'open-terminal.ps1'), 'utf8')));
console.log('Prepared the two-file cosmetics update in ' + output);
