import test from 'node:test';
import assert from 'node:assert/strict';
import path from 'node:path';
import {runtimeClasspath,normalizeRuntimeArguments} from '../tools/runtime-classpath.mjs';

const lib=(artifact,version,classifier='')=>`C:/fixture/libraries/org/ow2/asm/${artifact}/${version}/${artifact}-${version}${classifier}.jar`;
test('runtime tests keep one latest ASM artifact regardless of cached launch order',()=>{
  for(const input of [[lib('asm','9.6'),lib('asm','9.10.1')],[lib('asm','9.10.1'),lib('asm','9.6')]]) {
    const cp=runtimeClasspath([...input,lib('asm-tree','9.10.1'),lib('asm-all','5.2'),'C:/fixture/client.jar']);
    assert.deepEqual(new Set(cp),new Set([lib('asm','9.10.1'),lib('asm-tree','9.10.1'),'C:/fixture/client.jar']));
  }
});
test('native classifiers, non-Maven entries and untouched JVM/game options survive normalization',()=>{
  const native='C:/fixture/libraries/org/lwjgl/lwjgl/3.3.3/lwjgl-3.3.3-natives-windows.jar';
  const ordinary='C:/fixture/libraries/org/lwjgl/lwjgl/3.3.3/lwjgl-3.3.3.jar';
  const args=['-Xmx2G','-cp',[lib('asm','9.6'),native,ordinary,lib('asm','9.10.1'),'client.jar'].join(path.delimiter),'Main','--gameDir','isolated'];
  const normalized=normalizeRuntimeArguments(args);
  assert.equal(args[2].includes('asm-9.6.jar'),true);
  assert.equal(normalized[2].includes('asm-9.6.jar'),false);
  assert.equal(normalized[2].includes(native),true);
  assert.equal(normalized[2].includes(ordinary),true);
  assert.deepEqual(normalized.slice(3),args.slice(3));
});
