import fs from 'node:fs';
import path from 'node:path';
import test from 'node:test';
import assert from 'node:assert/strict';
import {ROOT, readJson, javaHome, command} from '../tools/common.mjs';

test('MLG prediction uses collision surfaces and bounded work', async () => {
    const runtime = readJson(path.join(ROOT, 'build/runtime/classpath.json'));
    const classes = path.join(ROOT, 'build/runtime/landing-prediction-tests');
    fs.mkdirSync(classes, {recursive:true});
    const java = javaHome();
    const log = path.join(ROOT, 'build/logs/landing-prediction-tests.log');
    const source = path.join(ROOT, 'runtime/src/test/java/org/badlion/client/LandingPredictionTest.java');
    assert.equal(await command(path.join(java, 'bin/javac'), ['--release','17','-cp',runtime.classes,'-d',classes,source], {log}), 0);
    assert.equal(await command(path.join(java, 'bin/java'), ['-cp',[classes,runtime.classes].join(path.delimiter),'org.badlion.client.LandingPredictionTest'], {log}), 0);
});
