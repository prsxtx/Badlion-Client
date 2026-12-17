import fs from 'node:fs';
import path from 'node:path';
import { unzipSync } from 'fflate';
import { ROOT, readJson, javaHome, command, sha256 } from './common.mjs';
const report = readJson(path.join(ROOT, 'build/source-builds-OneConfig-26.3.json'))[0];
const oneconfig = report.artifacts['26.3'].find(f => path.basename(f).startsWith('OneConfig-'));
const outer = unzipSync(fs.readFileSync(oneconfig));
const api = outer['META-INF/jars/adventure-platform-api-4.4.1.jar'];
const platform = unzipSync(outer['META-INF/jars/adventure-platform-fabric-7.2.0.jar']);
const shared = platform['META-INF/jars/adventure-platform-mod-shared-7.2.0.jar'];
for (const [name, bytes] of [['api', api], ['shared', shared]]) {
  const folder = path.join(ROOT, '.cache/adventure-inspection'); fs.mkdirSync(folder, { recursive: true });
  const jar = path.join(folder, name + '.jar'); fs.writeFileSync(jar, bytes);
  for (const type of ['AudienceProvider', 'AudienceProvider$Builder']) {
    const classes = unzipSync(bytes);
    console.log(`${name} ${type}: ${sha256(classes['net/kyori/adventure/platform/' + type + '.class'])}`);
    await command(path.join(javaHome(), 'bin/javap'), ['-p', '-s', '-c', '-classpath', jar, 'net.kyori.adventure.platform.' + type], { log: path.join(folder, name + '-' + type.replace('$', '-') + '.txt') });
  }
}
