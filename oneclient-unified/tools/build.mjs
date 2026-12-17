import fs from 'node:fs';
import path from 'node:path';
import { unzipSync, strFromU8 } from 'fflate';
import { ROOT, readJson, writeJson, walk, javaHome, command } from './common.mjs';

const args = process.argv.slice(2);
const option = name => args.find(a => a.startsWith(`--${name}=`))?.slice(name.length + 3);
const reportFile = path.join(ROOT, 'build', option('module') ? `source-builds-${option('module')}-${option('version') ?? 'all'}.json` : 'source-builds.json');
const targets = readJson(path.join(ROOT, 'config/versions.json')).filter(v => !option('version') || v.minecraft === option('version'));
if (!targets.length) throw Error('Unknown Minecraft version');
const upstreams = readJson(path.join(ROOT, 'config/upstreams.json'));
const runtime = readJson(path.join(ROOT, 'build/runtime/classpath.json'));
const java = javaHome();
const tasks = new Map();
const plan = [];

for (const upstream of upstreams) {
  if (option('module') && upstream.name !== option('module')) continue;
  const applicable = targets.filter(v => v.modules.includes(upstream.name));
  if (!applicable.length) continue;
  const moduleDir = path.join(ROOT, 'modules', upstream.name);
  const stonecutter = fs.existsSync(path.join(moduleDir, 'stonecutter.gradle.kts'));
  const entry = { name: upstream.name, targets: [], tasks: new Set() };
  for (const target of applicable) {
    const sv = target.sourceVersion;
    let node = '', directories = [], buildTasks = [];
    if (upstream.name === 'OneConfig') {
      node = `minecraft:${sv}-${target.loader}`;
      buildTasks = [`:${node}:bundleJar`, target.loader === 'ornithe' ? ':modules:compose-bundle:ornitheJar' : ':modules:compose-bundle:jar'];
      directories = [`minecraft/versions/${sv}-${target.loader}/build/dist`, 'modules/compose-bundle/build/libs'];
    } else if (upstream.name === 'PolyPlus') {
      node = `${sv}-${target.loader}`; buildTasks = [`:${node}:assemble`]; directories = [`versions/${node}/build/libs`];
    } else if (stonecutter) {
      node = sv; buildTasks = [`:${node}:assemble`]; directories = [`versions/${node}/build/libs`];
    } else if (upstream.name === 'spark') {
      buildTasks = [':spark-ornithe:assemble']; directories = ['spark-ornithe/build/libs'];
    } else if (upstream.name === 'Argentum') {
      buildTasks = [':assemble', ':extras:assemble', ':cera:assemble']; directories = ['build/libs'];
    } else if (upstream.name === 'SmartSearch') {
      buildTasks = [target.loader === 'ornithe' ? ':ornitheJar' : ':jar']; directories = ['build/libs'];
    } else { buildTasks = [':assemble']; directories = ['build/libs']; }
    buildTasks.forEach(t => entry.tasks.add(t));
    entry.targets.push({ ...target, node, directories });
  }
  entry.tasks = [...entry.tasks]; plan.push(entry);
}
writeJson(path.join(ROOT, 'build/build-plan.json'), plan);
if (args.includes('--plan')) { console.log(JSON.stringify(plan, null, 2)); process.exit(0); }

function outputs(moduleName, target) {
  const result = [];
  for (const dir of target.directories) {
    const folder = path.join(ROOT, 'modules', moduleName, dir);
    const candidates = walk(folder).filter(f => f.endsWith('.jar') && !/-(?:sources|javadoc|dev|dev-shadow|test|tests)\.jar$/.test(f));
    const byId = new Map();
    for (const file of candidates) {
      const small = unzipSync(fs.readFileSync(file), { filter: e => e.name === 'fabric.mod.json' });
      if (!small['fabric.mod.json']) continue;
      const meta = JSON.parse(strFromU8(small['fabric.mod.json']));
      if (moduleName === 'SmartSearch' || meta.id === 'compose-multiplatform') {
        const ornithe = /ornithe/.test(meta.version);
        if (ornithe !== (target.loader === 'ornithe')) continue;
      }
      const prior = byId.get(meta.id);
      if (prior) throw Error(`Ambiguous production JARs for ${moduleName}/${target.minecraft}/${meta.id}: ${prior}, ${file}`);
      byId.set(meta.id, file);
    }
    if (!byId.size) throw Error(`No production mod JAR found in ${folder}`);
    result.push(...byId.values());
  }
  return result;
}

const report = [];
const queue = [...plan];
const concurrency = Number(option('jobs') ?? '2');
async function worker() {
  while (queue.length) {
    const item = queue.shift();
    const moduleDir = path.join(ROOT, 'modules', item.name);
    const log = path.join(ROOT, 'build/logs', `${item.name}.log`);
    console.log(`Building ${item.name} (${item.targets.map(t => t.minecraft).join(', ')})`);
    const wrapperJar = path.join(moduleDir, 'gradle/wrapper/gradle-wrapper.jar');
    const buildArgs = [...item.tasks, '--console=plain', '--no-daemon', '--max-workers=2', '-Dorg.gradle.jvmargs=-Xmx3G',
      '-Dfabric.loom.ci=true',
      '-Pkotlin.compiler.execution.strategy=in-process',
      '-I', path.join(ROOT, 'gradle/unified.init.gradle'), `-Doneclient.unified.runtime=${runtime.jar}`];
    if (args.includes('--offline')) buildArgs.push('--offline');
    if (item.name === 'spark') buildArgs.push(`-PunifiedSourceVersion=0+source.${upstreams.find(u => u.name === item.name).commit.slice(0, 12)}`);
    const exe = path.join(java, 'bin', 'java');
    const callArgs = ['-Xmx64m', '-classpath', wrapperJar, 'org.gradle.wrapper.GradleWrapperMain', ...buildArgs];
    const status = { name: item.name, status: 'building', tasks: item.tasks, artifacts: {} };
    report.push(status); writeJson(reportFile, report);
    try {
      const code = await command(exe, callArgs, { cwd: moduleDir, log, timeoutMs: 30 * 60_000,
        env: { JAVA_HOME: java, GIT_TERMINAL_PROMPT: '0' } });
      if (code) throw Error(`Gradle exited ${code}; see ${log}`);
      for (const target of item.targets) status.artifacts[target.minecraft] = outputs(item.name, target);
      status.status = 'built'; console.log(`Built ${item.name}`);
    } catch (e) { status.status = 'failed'; status.error = e.message; console.log(`FAILED ${item.name}: ${e.message}`); }
    writeJson(reportFile, report);
  }
}
await Promise.all(Array.from({ length: Math.max(1, Math.min(concurrency, 4)) }, worker));
if (option('module')) {
  console.log(`Module build result: ${report[0]?.status}`); if (report.some(r => r.status !== 'built')) process.exitCode = 1;
} else {
  await import('./assemble.mjs');
}
