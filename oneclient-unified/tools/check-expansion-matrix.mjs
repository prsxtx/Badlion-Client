import fs from 'node:fs';
import path from 'node:path';
import {execFileSync, spawn} from 'node:child_process';
import {ROOT, readJson, writeJson, javaHome} from './common.mjs';

const python = path.join(process.env.LOCALAPPDATA, 'Programs/Python/Python312/python.exe');
const targets = readJson(path.join(ROOT, 'config/versions.json'));
const release = process.argv.includes('--release');
const reportDirectory = path.join(ROOT, release ? 'build/expansion60-release' : 'build/expansion60');
const results = [];
const report = path.join(reportDirectory, 'runtime-matrix.json');
const previous = process.argv.includes('--resume') && fs.existsSync(report) ? readJson(report).results : [];
for (const {minecraft} of targets) {
    const buildArgs = [path.join(ROOT, 'tools/build-expansion-candidate.py'), '--minecraft', minecraft];
    if (release) buildArgs.push('--version', '0.1.56', '--output', 'D:/Badlion-Builds/0.1.56', '--report', path.join(reportDirectory,'artifacts.json'));
    execFileSync(python, buildArgs, {cwd:ROOT, windowsHide:true, stdio:'inherit'});
    const artifact = readJson(path.join(reportDirectory, 'artifacts.json')).find(row => row.minecraft === minecraft);
    const accepted = previous.find(row => row.minecraft === minecraft && row.sha256 === artifact.sha256 && row.passed);
    if (accepted) {
        results.push(accepted);
        console.log(`${minecraft}: reused matching startup evidence (${results.length}/${targets.length})`);
        continue;
    }
    const code = await new Promise((resolve, reject) => {
        const child = spawn(process.execPath, [path.join(ROOT, 'tools/run-runtime-test.mjs'), minecraft, artifact.artifact, '120'], {
            cwd:ROOT, windowsHide:true, stdio:'inherit', env:{...process.env, UNIFIED_RUNTIME_JAVA_HOME:javaHome()},
        });
        child.once('error', reject); child.once('close', resolve);
    });
    const runtime = readJson(path.join(ROOT, 'build/runtime-tests', minecraft, 'last-run.json'));
    results.push({minecraft, passed:code === 0 && runtime.startupPassed, artifact:artifact.artifact, sha256:artifact.sha256, runtime});
    writeJson(report, {published:false, kind:'isolated-offline-startup-only', completed:false, results});
    console.log(`${minecraft}: startup ${results.at(-1).passed ? 'PASS' : 'FAIL'} (${results.length}/${targets.length})`);
}
writeJson(report, {published:false, kind:'isolated-offline-startup-only', completed:true, passed:results.every(row => row.passed), results});
if (results.some(row => !row.passed)) process.exitCode = 1;
