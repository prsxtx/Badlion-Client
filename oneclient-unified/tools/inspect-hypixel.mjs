import fs from 'node:fs';
import path from 'node:path';
import { unzipSync } from 'fflate';
import { ROOT, readJson, javaHome, command, sha256 } from './common.mjs';
const folder = path.join(ROOT, 'build/inspection/1.21.1');
const data = readJson(path.join(folder, 'hypixel-data.json'))[0];
const api = readJson(path.join(folder, 'mod-api-1.0.1.json')).find(f => f.metadata.id === 'net_hypixel_mod-api');
for (const [name, item] of [['data', data], ['embedded', api]]) {
  const entries = unzipSync(fs.readFileSync(item.file));
  for (const type of ['net.hypixel.data.type.GameType', 'net.hypixel.data.rank.PlayerRank']) {
    console.log(`${name} ${type}: ${sha256(entries[type.replaceAll('.', '/') + '.class'])}`);
    const log = path.join(folder, name + '-' + type.split('.').pop() + '.txt');
    fs.writeFileSync(log, '');
    await command(path.join(javaHome(), 'bin/javap'), ['-p', '-s', '-c', '-constants', '-classpath', item.file, type], {log});
  }
  for (const file of ['META-INF/maven/net.hypixel/hypixel-data/pom.properties', 'META-INF/maven/net.hypixel/hypixel-data/pom.xml'])
    console.log(`${name} ${file}: ${sha256(entries[file])}`);
}
