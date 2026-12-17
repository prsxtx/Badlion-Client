import test from 'node:test';
import assert from 'node:assert/strict';
import path from 'node:path';
import { ROOT, javaHome, readJson, command, walk, download } from '../tools/common.mjs';

test('component metadata bridge preserves original identities without adding loader mods', async () => {
  const runtime = readJson(path.join(ROOT, 'build/runtime/classpath.json'));
  const java = javaHome(), cp = [runtime.classes, runtime.loader, runtime.gson].join(path.delimiter);
  const sources = walk(path.join(ROOT, 'runtime/src/test/java')).filter(p => p.endsWith('.java'));
  const log = path.join(ROOT, 'build/logs/runtime-test.log');
  const classes = path.join(ROOT, 'build/runtime/test-classes');
  assert.equal(await command(path.join(java, 'bin/javac'), ['--release', '17', '-encoding', 'UTF-8', '-cp', cp, '-d', classes, ...sources], { log }), 0, `See ${log}`);
  assert.equal(await command(path.join(java, 'bin/java'), ['-cp', [classes, cp].join(path.delimiter), 'org.oneclient.unified.runtime.UnifiedPlatformTest'], { log }), 0, `See ${log}`);
  for (const probe of ['org.badlion.titans.ClientPolicyTest', 'org.badlion.client.performance.FrameWindowTest', 'org.badlion.titans.cosmetics.AsyncRenderPriorityTest', 'org.badlion.titans.ModelLodTest', 'org.badlion.client.waypoints.LocalWaypointsTest'])
    assert.equal(await command(path.join(java, 'bin/java'), ['-cp', [classes, cp].join(path.delimiter), probe], { log }), 0, `See ${log}`);
});

test('runtime bridge also works with the older Gson API present in legacy Minecraft', async () => {
  const runtime = readJson(path.join(ROOT, 'build/runtime/classpath.json'));
  const gson = await download('https://repo.maven.apache.org/maven2/com/google/code/gson/gson/2.2.4/gson-2.2.4.jar', path.join(ROOT, '.cache/runtime-libs/gson-2.2.4.jar'));
  const java = javaHome(), classes = path.join(ROOT, 'build/runtime/legacy-test-classes');
  const cp = [runtime.classes, runtime.loader, gson].join(path.delimiter);
  const log = path.join(ROOT, 'build/logs/runtime-legacy-test.log');
  const sources = walk(path.join(ROOT, 'runtime/src/test/java')).filter(p => p.endsWith('.java'));
  assert.equal(await command(path.join(java, 'bin/javac'), ['--release', '17', '-encoding', 'UTF-8', '-cp', cp, '-d', classes, ...sources], { log }), 0, `See ${log}`);
  assert.equal(await command(path.join(java, 'bin/java'), ['-cp', [classes, cp].join(path.delimiter), 'org.oneclient.unified.runtime.UnifiedPlatformTest'], { log }), 0, `See ${log}`);
  for (const probe of ['org.badlion.titans.ClientPolicyTest', 'org.badlion.client.performance.FrameWindowTest', 'org.badlion.titans.cosmetics.AsyncRenderPriorityTest', 'org.badlion.titans.ModelLodTest', 'org.badlion.client.waypoints.LocalWaypointsTest'])
    assert.equal(await command(path.join(java, 'bin/java'), ['-cp', [classes, cp].join(path.delimiter), probe], { log }), 0, `See ${log}`);
});
