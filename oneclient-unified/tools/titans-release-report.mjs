import fs from 'node:fs';
import path from 'node:path';
import {createHash} from 'node:crypto';
import {unzipSync, strFromU8} from 'fflate';
import {ROOT, readJson, sha256, writeJson} from './common.mjs';

const buildVersion = process.argv[2] ?? '0.1.0';
if (!/^\d+\.\d+\.\d+$/.test(buildVersion)) throw Error('Supply a client build version, for example 0.1.7');
const gameplayRelease = buildVersion.localeCompare('0.1.10', undefined, {numeric:true}) >= 0;
const cobwebApproaches = buildVersion.localeCompare('0.1.11', undefined, {numeric:true}) >= 0;

function recordedProbe(minecraft, hash) {
 const directory = path.join(ROOT, 'build/runtime-tests', minecraft, 'runs');
 if (!fs.existsSync(directory)) return null;
 const runs = fs.readdirSync(directory).filter(name => name.startsWith('brand-nametag-')).sort().reverse();
 for (const run of runs) {
  const result = path.join(directory, run, 'probe-result.json');
  if (!fs.existsSync(result)) continue;
  const probe = readJson(result);
  if (probe.minecraft === minecraft && probe.sha256 === hash) return {...probe, startupPassed:probe.passed === true};
 }
 return null;
}

// Verify the actual assembled bytes, rather than inferring contents from successful source builds.
const required = [
 'org/badlion/titans/TitansApi.class', 'org/badlion/titans/SocialState.class',
 'org/badlion/titans/geometry/ClothSimulation.class',
 'org/badlion/titans/geometry/PremiumAttachments.class',
 'org/badlion/titans/geometry/PremiumWorldEffects.class',
 'org/badlion/titans/geometry/SpraySurface.class',
 'org/badlion/titans/geometry/SprayArt.class',
 'org/polyfrost/behindyou/client/FreeLook.class',
 'org/polyfrost/behindyou/mixin/client/Mixin_FreeLookInput.class',
 'org/polyfrost/polyplus/client/titans/TitansSocial.class',
 'org/polyfrost/polyplus/client/titans/TitansComfort.class',
 'org/polyfrost/polyplus/client/titans/TitansCloth.class',
 'org/polyfrost/polyplus/client/titans/TitansItems.class',
 'org/polyfrost/polyplus/client/titans/TitansPremium.class',
 'org/polyfrost/polyplus/client/titans/TitansSprays.class',
 'org/polyfrost/polyplus/client/titans/TitansWorldRenderer.class',
 'org/polyfrost/polyplus/client/gui/wardrobe/TitansPhotoStudioKt.class',
 'org/polyfrost/polyplus/client/gui/wardrobe/TitansSprayWheel.class',
 'org/polyfrost/polyplus/client/gui/preview/TitansStudioPose.class',
 'org/polyfrost/polyplus/mixin/client/MixinClientBrandRetriever.class',
 'org/polyfrost/polyplus/client/gui/TitansSocialPanelKt.class',
 'org/polyfrost/oneconfig/api/config/v1/ProfileTrash.class',
 'org/polyfrost/evergreenhud/client/hud/WatermarkHud.class',
 'org/polyfrost/evergreenhud/client/hud/LightHud.class',
 'org/polyfrost/evergreenhud/client/hud/EnabledModulesHud.class',
 'org/polyfrost/evergreenhud/client/hud/KeybindListHud.class',
 'META-INF/badlion/titans/wardrobe-README.txt',
 'META-INF/licenses/titans/LICENSE-CC0.txt',
 'assets/badlion_client/logo.png',
];
const targets = readJson(path.join(ROOT, 'config/versions.json'));
const minecraft = process.argv.find(arg => arg.startsWith('--minecraft='))?.slice(12);
if (minecraft && !targets.some(target => target.minecraft === minecraft)) throw Error('Unknown Minecraft target');
const previous = minecraft ? readJson(path.resolve(ROOT, '../docs/titans-port/artifacts-latest.json')) : null;
const logoHash = sha256(fs.readFileSync(path.join(ROOT, 'branding/logo.png')));
const versions = [];
for (const target of targets) {
 if (minecraft && target.minecraft !== minecraft) {
  const entry = previous.versions.find(version => version.minecraft === target.minecraft);
  if (!entry?.artifactChecksPassed || sha256(fs.readFileSync(path.join(ROOT, entry.artifact))) !== entry.sha256)
   throw Error(`The unchanged ${target.minecraft} artifact no longer matches its previous verification`);
  versions.push({...entry, buildVersion:entry.buildVersion ?? previous.buildVersion});
  continue;
 }
 const file = path.join(ROOT, 'dist', `Badlion-Client-${target.minecraft}-${target.loader}-${buildVersion}.jar`);
 const report = readJson(file.replace(/\.jar$/, '.report.json'));
 const bytes = fs.readFileSync(file), hash = sha256(bytes), names = new Set();
 const wanted = new Set([...required, 'fabric.mod.json', 'mixins.behindyouv3.json', 'mixins.crashpatch.json', 'mixins.polyplus.json']);
 const entries = unzipSync(bytes, {filter(entry) { names.add(entry.name); return wanted.has(entry.name); }});
 const errors = required.filter(name => !names.has(name)).map(name => `Missing ${name}`);
 if (gameplayRelease) for (const name of [
  'org/badlion/client/LandingPrediction.class',
  'org/polyfrost/crosshair/config/CrosshairDesign.class',
  'org/polyfrost/crosshair/ui/CrosshairCustomizerKt.class',
  'org/polyfrost/crosshair/mixin/HiddenGuiCrosshairMixin.class',
  'org/polyfrost/polyplus/client/features/MlgCobwebHelper.class',
 ]) if (!names.has(name)) errors.push('Missing ' + name);
 if (hash !== report.sha256) errors.push('Artifact/report checksum mismatch');
 if (report.sourceBuilds.length !== target.modules.length) errors.push('Source project count mismatch');
 const descriptor = JSON.parse(strFromU8(entries['fabric.mod.json']));
 if (descriptor.id !== 'oneclient_unified' || descriptor.name !== 'Badlion Client') errors.push('Incorrect client descriptor');
 if (!descriptor.version.endsWith(`+unified.${buildVersion}.mc.${target.minecraft}`)) errors.push('Incorrect client build version');
 if (descriptor.jars?.length || [...names].some(name => name.endsWith('.jar'))) errors.push('Nested JAR present');
 if (sha256(entries['assets/badlion_client/logo.png']) !== logoHash) errors.push('Supplied logo changed');
 if (names.has('assets/adin/models/wardrobe/README.txt')) errors.push('Uppercase resource path remains');
 const mixins = JSON.parse(strFromU8(entries['mixins.behindyouv3.json']));
 if (!mixins.client.includes('client.Mixin_FreeLookInput')) errors.push('FreeLook input hook not registered');
 // Stonecutter keeps comments around class-name entries; Mixin's Gson reader accepts them.
 const clientMixins = JSON.parse(strFromU8(entries['mixins.polyplus.json'])
  .replace(/\/\*[\s\S]*?\*\//g, '').replace(/^[\t ]*\/\/.*$/gm, ''));
 if (target.minecraft === '1.8.9' && buildVersion.localeCompare('0.1.12', undefined, {numeric:true}) >= 0 &&
   (![...(clientMixins.client ?? []), ...(clientMixins.mixins ?? [])].includes('compat.pylon.MixinLegacyWindowClass') ||
    !names.has('org/polyfrost/polyplus/mixin/compat/pylon/MixinLegacyWindowClass.class')))
  errors.push('Legacy Windows class compatibility hook is missing');
 if (!clientMixins.client.includes('client.MixinClientBrandRetriever')) errors.push('F3 client brand hook not registered');
 if (cobwebApproaches && (!clientMixins.client.includes('client.MixinMlgHud') ||
    !names.has('org/polyfrost/polyplus/mixin/client/MixinMlgHud.class') ||
    !names.has('org/badlion/client/LandingPrediction$Approach.class'))) errors.push('Cobweb approach HUD is missing');
 const sound = JSON.parse(strFromU8(entries['mixins.crashpatch.json']));
 if (gameplayRelease && [...(sound.mixins ?? []), ...(sound.client ?? [])].includes('Mixin_WarnIfConnectionStuck'))
  errors.push('Connection warning is still registered');
 if (target.minecraft === '26.3') {
  if (!names.has('org/polyfrost/crashpatch/mixin/Mixin_SoundShutdownQueue.class') || !sound.mixins.includes('Mixin_SoundShutdownQueue')) errors.push('Sound shutdown correction missing');
 } else if (sound.mixins.includes('Mixin_SoundShutdownQueue')) errors.push('26.3-only sound hook registered on another Minecraft version');
 const smoke = recordedProbe(target.minecraft, hash) ?? (report.runtimeSmoke?.sha256 === hash ? report.runtimeSmoke : null);
 versions.push({minecraft:target.minecraft, buildVersion, loader:target.loader, sourceVersion:target.sourceVersion,
  sourceProjects:target.modules.length, artifact:path.relative(ROOT, file).replaceAll('\\','/'), bytes:bytes.length,
  sha256:hash, artifactChecksPassed:!errors.length, errors,
  sha1:createHash('sha1').update(bytes).digest('hex'),
  sourceBuildVerified:true, latestArtifactSmoke:smoke, fullGameUiVerified:false, authenticatedCrossVersionVerified:false});
 console.log(`${target.minecraft}: ${errors.length ? errors.join('; ') : 'artifact contents/checksum/logo/mixin registration verified'}`);
}
const directory = path.resolve(ROOT, '../docs/titans-port');
if (versions.every(v=>v.artifactChecksPassed)) writeJson(path.join(ROOT,'config/managed-client-artifacts.json'),versions.map(v=>({minecraft:v.minecraft,sha1:v.sha1})));
writeJson(path.join(directory, 'artifacts-latest.json'), {generated:new Date().toISOString(), buildVersion, logoSha256:logoHash,
 notes:['Source/build and archive checks do not verify actual gameplay or online rendering.',
 'Older smoke tests refer only to their recorded checksums; they never automatically verify a rebuilt JAR.'], versions});
const rows = versions.map(v => `| ${v.minecraft} | ${v.loader} | ${v.sourceProjects} | ${v.artifactChecksPassed?'PASS':'FAIL'} | ${v.latestArtifactSmoke?.startupPassed?'PASS':'offen'} | \`${v.sha256}\` |`);
fs.writeFileSync(path.join(directory, 'ARTIFACTS.md'), '# Aktuelle Client-Artefakte\n\n'+
 `Builds: ${versions.map(v=>`${v.minecraft}: ${v.buildVersion}`).join(', ')}. Die vollständigen Dateien liegen unter \`oneclient-unified/dist\`. Starttests gelten ausschließlich für die jeweils protokollierte SHA-256. Ein erneuter Build übernimmt keine frühere Spielabnahme.\n\n`+
 '| Minecraft | Loader | Quellprojekte | Dateiinhalt/Logo/Hooks | Start dieser SHA | SHA-256 |\n|---|---|---:|---|---|---|\n'+rows.join('\n')+'\n\n'+
 'Normale vollständige UI-/Spieltests und angemeldeter Austausch zwischen Versionen stehen weiter aus. Detaillierte Angaben: `artifacts-latest.json`, `inventory.json` und `STATUS.md`.\n');
if (versions.some(v => !v.artifactChecksPassed)) process.exitCode = 1;
