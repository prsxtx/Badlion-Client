import fs from 'node:fs';
import path from 'node:path';
import {ROOT} from './common.mjs';

/** Apply the user's silent-test preference only to our isolated development instances. */
export function muteTestInstance(instance, isolatedRoot = path.join(ROOT, 'build/runtime-tests')) {
  const base = path.resolve(isolatedRoot);
  const target = path.resolve(instance);
  if (!target.startsWith(base + path.sep)) throw Error('Refusing to change options outside the isolated runtime-test directory');
  fs.mkdirSync(target, {recursive:true});
  const file = path.join(target, 'options.txt');
  const lines = fs.existsSync(file) ? fs.readFileSync(file, 'utf8').split(/\r?\n/) : [];
  const keys = ['soundCategory_master', 'soundCategory_music', 'soundCategory_record', 'soundCategory_weather',
    'soundCategory_block', 'soundCategory_hostile', 'soundCategory_neutral', 'soundCategory_player',
    'soundCategory_ambient', 'soundCategory_voice', 'soundVolume', 'musicVolume'];
  const remaining = lines.filter(line => line && !keys.some(key => line.startsWith(key + ':')) && !line.startsWith('narrator:') && !line.startsWith('onboardAccessibility:'));
  fs.writeFileSync(file, [...remaining, ...keys.map(key => `${key}:0.0`), 'narrator:0', 'onboardAccessibility:false', ''].join('\n'));
}

if (process.argv[1]?.replaceAll('\\', '/').endsWith('/runtime-test-options.mjs')) {
  for (const entry of fs.readdirSync(path.join(ROOT, 'build/runtime-tests'), {withFileTypes:true}))
    if (entry.isDirectory()) muteTestInstance(path.join(ROOT, 'build/runtime-tests', entry.name));
  console.log('Muted every isolated Minecraft test instance.');
}
