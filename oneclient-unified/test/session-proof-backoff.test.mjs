import fs from 'node:fs';
import path from 'node:path';
import test from 'node:test';
import assert from 'node:assert/strict';
import {ROOT, javaHome, command} from '../tools/common.mjs';

test('background verification backs off per session, survives clock wrap, and resets after success', async () => {
    const classes = path.join(ROOT, 'build/runtime/session-proof-tests');
    fs.mkdirSync(classes, {recursive:true});
    const log = path.join(ROOT, 'build/logs/session-proof-tests.log');
    const production = path.join(ROOT, 'modules/PolyPlus/src/main/java/org/polyfrost/polyplus/client/network/http/SessionProofBackoff.java');
    const harness = path.join(ROOT, 'test/fixtures/stability/SessionProofBackoffTest.java');
    assert.equal(await command(path.join(javaHome(), 'bin/javac'), ['--release','17','-d',classes,production,harness], {log}), 0);
    assert.equal(await command(path.join(javaHome(), 'bin/java'), ['-ea','-cp',classes,
        'org.polyfrost.polyplus.client.network.http.SessionProofBackoffTest'], {log}), 0);
});
