import fs from 'node:fs';
import path from 'node:path';
import { createHash } from 'node:crypto';
import { execFileSync } from 'node:child_process';

const deploy = import.meta.dirname;
const source = path.resolve(deploy, '../../src/service/cosmetics');
const packageDir = path.join(deploy, 'package');
const digest = value => createHash('sha256').update(value).digest('hex');
const read = file => fs.readFileSync(file, 'utf8').replaceAll('\r\n', '\n');
fs.mkdirSync(packageDir, { recursive: true });
const serviceFiles = ['server.mjs', 'private-sync.mjs'];
const deployFiles = ['update.sh', 'rollback.sh', 'patch_dockerfile.py'];
const checksums = [];
for (const name of serviceFiles) {
  const data = read(path.join(source, name));
  fs.writeFileSync(path.join(packageDir, name), data);
  checksums.push(`${digest(data)}  ${name}`);
}
const baselineServer = read(path.join(deploy, '../free-cosmetics/package/server.mjs'));
fs.writeFileSync(path.join(packageDir, 'baseline-server.mjs.sha256'), digest(baselineServer) + '\n');
for (const name of deployFiles) {
  const data = read(path.join(deploy, name));
  fs.writeFileSync(path.join(packageDir, name), data);
  checksums.push(`${digest(data)}  ${name}`);
}
fs.writeFileSync(path.join(packageDir, 'sources.sha256'), checksums.join('\n') + '\n');
const archive = path.join(deploy, 'titans-private-sync-20261112.tar.gz');
execFileSync('tar', ['-czf', archive, '-C', packageDir, ...serviceFiles, ...deployFiles,
  'baseline-server.mjs.sha256', 'sources.sha256']);
fs.writeFileSync(path.join(deploy, 'archive.sha256'), digest(fs.readFileSync(archive)) + '\n');
