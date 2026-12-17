import fs from 'node:fs';
import path from 'node:path';
import { ROOT, download, javaHome, command, walk, writeJson } from './common.mjs';

const libs = path.join(ROOT, '.cache', 'runtime-libs');
const loader = await download('https://maven.fabricmc.net/net/fabricmc/fabric-loader/0.19.3/fabric-loader-0.19.3.jar', path.join(libs, 'fabric-loader-0.19.3.jar'));
const gson = await download('https://repo.maven.apache.org/maven2/com/google/code/gson/gson/2.13.2/gson-2.13.2.jar', path.join(libs, 'gson-2.13.2.jar'));
const java = javaHome();
const classes = path.join(ROOT, 'build', 'runtime', 'classes');
fs.mkdirSync(classes, { recursive: true });
const antiCheatShared = path.resolve(ROOT, '../integrations/badlion-anticheat/shared/src/main/java');
const sources = [
  ...walk(path.join(ROOT, 'runtime', 'src', 'main', 'java')),
  ...walk(antiCheatShared),
].filter(p => p.endsWith('.java'));
const log = path.join(ROOT, 'build', 'logs', 'runtime.log');
const cp = [loader, gson].join(path.delimiter);
let code = await command(path.join(java, 'bin', 'javac'), ['--release', '17', '-encoding', 'UTF-8', '-cp', cp, '-d', classes, ...sources], { log });
if (code) throw Error(`Runtime compilation failed; see ${log}`);
fs.cpSync(path.join(ROOT, 'runtime/src/main/resources'), classes, {recursive:true});
fs.cpSync(path.resolve(antiCheatShared, '../resources'), classes, {recursive:true});
const python = process.env.UNIFIED_PYTHON ?? (process.platform === 'win32' ? path.join(process.env.LOCALAPPDATA, 'Programs/Python/Python312/python.exe') : 'python3');
code = await command(python, [path.join(ROOT, 'tools/generate-model-lods.py')], {log});
if (code) throw Error(`Model LOD generation failed; see ${log}`);
const lodClasses = path.resolve(classes, 'assets/adin/models/lod');
if (!lodClasses.startsWith(path.resolve(ROOT, 'build/runtime/classes') + path.sep)) throw Error('LOD target outside generated runtime classes');
fs.rmSync(lodClasses, {recursive:true, force:true});
fs.cpSync(path.join(ROOT, 'build/generated-lods'), classes, {recursive:true});
// Shared Titans contracts and the original CC0 cosmetic assets accompany the direct classes.
const titans = path.resolve(ROOT, '../integrations/titans');
const resources = path.join(titans, 'src/main/resources');
if (fs.existsSync(resources)) fs.cpSync(resources, classes, {recursive:true});
const contracts = path.join(classes, 'META-INF/badlion/titans');
fs.mkdirSync(contracts, {recursive:true});
// Preserve provenance outside Minecraft's lowercase-only resource namespace.
const wardrobeReadme = path.join(classes, 'assets/adin/models/wardrobe/README.txt');
if (fs.existsSync(wardrobeReadme)) fs.renameSync(wardrobeReadme, path.join(contracts, 'wardrobe-README.txt'));
fs.copyFileSync(path.join(titans, 'protocol/ranks.json'), path.join(contracts, 'ranks.json'));
fs.copyFileSync(path.join(titans, 'protocol/service.json'), path.join(contracts, 'service.json'));
  fs.copyFileSync(path.join(titans, 'src/gametest/resources/hologram-markup.json'), path.join(contracts, 'hologram-markup.json'));
const service = JSON.parse(fs.readFileSync(path.join(titans, 'protocol/service.json'), 'utf8'));
fs.writeFileSync(path.join(classes, 'assets/adin/cosmetics/service.json'), JSON.stringify({endpoint:service.endpoint})+'\n');
fs.copyFileSync(path.join(titans, 'src/service/cosmetics/catalog.json'), path.join(contracts, 'catalog.json'));
const licenses = path.join(classes, 'META-INF/licenses/titans');
fs.mkdirSync(licenses, {recursive:true});
fs.copyFileSync(path.join(titans, 'LICENSE-Titans'), path.join(licenses, 'LICENSE-CC0.txt'));
const jarName = process.argv.find(argument => argument.startsWith('--jar-name='))?.slice('--jar-name='.length) ?? 'oneclient-unified-runtime.jar';
if (!/^[a-zA-Z0-9_-]+\.jar$/.test(jarName)) throw Error('Invalid runtime JAR name');
const jar = path.join(ROOT, 'build', 'runtime', jarName);
code = await command(path.join(java, 'bin', 'jar'), ['--create', '--file', jar, '-C', classes, '.'], { log });
if (code) throw Error(`Runtime JAR creation failed; see ${log}`);
writeJson(path.join(ROOT, 'build', 'runtime', 'classpath.json'), { loader, gson, classes, jar });
console.log(`Built integration runtime: ${jar}`);
