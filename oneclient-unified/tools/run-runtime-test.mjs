import fs from 'node:fs';
import path from 'node:path';
import { ROOT, readJson, command, writeJson, sha256 } from './common.mjs';
import {muteTestInstance} from './runtime-test-options.mjs';
import {normalizeRuntimeArguments} from './runtime-classpath.mjs';
const minecraft = process.argv[2] || '26.3';
const instance = path.join(ROOT, 'build/runtime-tests', minecraft);
const launch = readJson(path.join(instance, 'launch.json'));
const runtimeJava = process.env.UNIFIED_RUNTIME_JAVA_HOME ? path.join(process.env.UNIFIED_RUNTIME_JAVA_HOME, 'bin/java')
  : minecraft.startsWith('1.21.') && fs.existsSync('C:/Program Files/Java/jdk-21/bin/java.exe') ? 'C:/Program Files/Java/jdk-21/bin/java' : launch.java;
muteTestInstance(instance);
const supplied = process.argv[3];
if (!supplied) throw Error('Supply the complete or diagnostic JAR to test');
const artifact = path.resolve(ROOT, supplied);
const artifactHash = sha256(fs.readFileSync(artifact));
const runDirectory = path.join(instance, 'runs', `${artifactHash.slice(0, 12)}-${Date.now()}`);
const mods = path.join(runDirectory, 'mods'); fs.mkdirSync(mods, {recursive:true});
const dependencies = fs.existsSync(path.join(instance, 'mods')) ? path.join(instance, 'mods') : path.join(ROOT, '.cache/runtime-test-inputs', minecraft, 'mods');
for (const entry of fs.readdirSync(dependencies)) if (entry.endsWith('.jar') && entry !== 'oneclient-unified-test.jar' && !entry.startsWith('Badlion-Client-') && entry !== 'badlion-client.jar')
  fs.copyFileSync(path.join(dependencies, entry), path.join(mods, entry));
muteTestInstance(runDirectory);
const modFile = path.join(mods, 'oneclient-unified-test.jar');
fs.copyFileSync(artifact, modFile);
const runArgs = normalizeRuntimeArguments(launch.args);
const directoryOption = runArgs.indexOf('--gameDir');
if (directoryOption < 0) throw Error('Missing isolated game directory argument');
runArgs[directoryOption + 1] = runDirectory;
const nativeOption = runArgs.findIndex(a => a.startsWith('-Dorg.lwjgl.system.SharedLibraryExtractPath='));
if (nativeOption >= 0) runArgs[nativeOption] = `-Dorg.lwjgl.system.SharedLibraryExtractPath=${path.join(runDirectory, 'native-runtime')}`;
else runArgs.unshift(`-Dorg.lwjgl.system.SharedLibraryExtractPath=${path.join(runDirectory, 'native-runtime')}`);
const log = path.join(runDirectory, 'process.log');
const duration = Number(process.argv[4] || 240);
if (!Number.isFinite(duration) || duration < 10 || duration > 600) throw Error('Test duration must be 10–600 seconds');
fs.writeFileSync(log, '');
console.log(`Launching isolated ${minecraft} runtime test; bounded to ${duration} seconds. Log: ${log}`);
const exitCode = await command(runtimeJava, runArgs, { cwd: runDirectory, log, timeoutMs: duration * 1000 });
const contents = fs.readFileSync(log, 'utf8');
const timedOut = contents.includes('TIMEOUT after');
const criticalLines = contents.split(/\r?\n/).filter(line => /A mod crashed on startup|Could not execute entrypoint stage|Failed to initialize Mod Menu API entrypoint|Failed to load HUD from|Failed to add default HUD|Error loading companion plugin|NoClassDefFoundError|NoSuchMethodError|NoSuchFieldError|ExceptionInInitializerError|duplicate ASM classes|Mixin apply.*failed|MixinTransformerError|EXCEPTION_ACCESS_VIOLATION|fatal error has been detected/.test(line));
const crashReports = path.join(runDirectory, 'crash-reports');
if (fs.existsSync(crashReports)) for (const name of fs.readdirSync(crashReports)) if (name.endsWith('.txt')) criticalLines.push(`Minecraft crash report: ${name}`);
const rendererBackend = contents.includes('OneConfig GL renderer ready') ? 'OpenGL' : contents.includes('OneConfig native GUI renderer ready') ? 'Blaze' : null;
const rendererReady = rendererBackend !== null;
const windowBrandingApplied = contents.includes('Badlion Client window title and icon applied');
const windowBrandingErrors = contents.split(/\r?\n/).filter(line => line.includes('Could not apply window branding'));
const passed = rendererReady && !criticalLines.length && (timedOut || exitCode === 0);
const result = { artifact, sha256:artifactHash, minecraft, java:runtimeJava, exitCode, timedOut, rendererReady,
  startupPassed:passed, rendererBackend, criticalLines, windowBrandingApplied, windowBrandingErrors,
  audioMuted:true, freshProfile:true, authenticated:false, gameplayVerified:false,
  onlineFeaturesVerified:false, runDirectory, log, completed:new Date().toISOString() };
writeJson(path.join(instance, 'last-run.json'), result);
writeJson(path.join(runDirectory, 'result.json'), result);
const releaseReport = artifact.replace(/\.jar$/, '.report.json');
if (fs.existsSync(releaseReport)) {
  const report = readJson(releaseReport);
  if (report.sha256 === artifactHash) { report.runtimeSmoke = result; writeJson(releaseReport, report); }
}
console.log(`${minecraft}: startup ${passed ? 'passed' : 'failed'}, renderer ready: ${rendererReady}, critical diagnostics: ${criticalLines.length}, audio muted.`);
if (!passed) process.exitCode = 1;
