import fs from 'node:fs';
import path from 'node:path';
import { unzipSync, strFromU8 } from 'fflate';
import { ROOT, readJson, download, writeJson, sha256 } from './common.mjs';

// Cera's source build refers to three unpublished Maven-local library artifacts.
// Recover the exact library artifacts already shipped in the verified official Cera build.
// Cera itself is still rebuilt from its integrated Java sources.
const entries = readJson(path.join(ROOT, 'config/bundle-mods.json'));
const cera = entries.find(e => e.mc_version === '1.8.9' && /^mods\/cera-/.test(e.path));
if (!cera) throw Error('The verified launcher catalog does not contain Cera');
const file = await download(cera.downloads[0], path.join(ROOT, '.cache/legacy-inputs', path.posix.basename(cera.path)), { hash: cera.sha1, algorithm: 'sha1' });
const archive = unzipSync(fs.readFileSync(file));
const metadata = JSON.parse(strFromU8(archive['fabric.mod.json']));
const supplied = [];
for (const module of ['uniforms', 'shaderpack', 'gl']) {
  const nested = metadata.jars.find(j => path.posix.basename(j.file) === `${module}-dev.jar`);
  if (!nested || !archive[nested.file]) throw Error(`The official Cera build does not ship ${module}-dev.jar`);
  const bytes = archive[nested.file];
  const folder = path.join(ROOT, '.cache/legacy-maven/com/ventooth/swansong', module, 'dev');
  fs.mkdirSync(folder, { recursive: true });
  fs.writeFileSync(path.join(folder, `${module}-dev.jar`), bytes);
  fs.writeFileSync(path.join(folder, `${module}-dev.pom`), `<?xml version="1.0" encoding="UTF-8"?>\n<project xmlns="http://maven.apache.org/POM/4.0.0"><modelVersion>4.0.0</modelVersion><groupId>com.ventooth.swansong</groupId><artifactId>${module}</artifactId><version>dev</version></project>\n`);
  supplied.push({ gav: `com.ventooth.swansong:${module}:dev`, sha256: sha256(bytes), source: cera.downloads[0], outerSha1: cera.sha1, entry: nested.file });
}
writeJson(path.join(ROOT, 'build/legacy-libraries.json'), supplied);
console.log(`Prepared ${supplied.length} exact Cera library dependencies from the SHA-1-verified official build.`);
