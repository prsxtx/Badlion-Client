import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { createHash } from 'node:crypto';
import { spawn } from 'node:child_process';

export const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
export const readJson = p => JSON.parse(fs.readFileSync(p, 'utf8').replace(/^\uFEFF/, ''));
export const writeJson = (p, value) => { fs.mkdirSync(path.dirname(p), { recursive: true }); fs.writeFileSync(p, JSON.stringify(value, null, 2) + '\n'); };
export const sha256 = bytes => createHash('sha256').update(bytes).digest('hex');
export function walk(dir, filter = () => true) {
  if (!fs.existsSync(dir)) return [];
  return fs.readdirSync(dir, { withFileTypes: true }).flatMap(e => {
    if (!filter(e)) return [];
    const p = path.join(dir, e.name);
    return e.isDirectory() ? walk(p, filter) : [p];
  });
}
export function javaHome() {
  const candidates = [process.env.UNIFIED_JAVA_HOME, process.env.JAVA_HOME, 'C:/Program Files/Java/jdk-25'];
  const found = candidates.find(p => p && fs.existsSync(path.join(p, 'bin', process.platform === 'win32' ? 'javac.exe' : 'javac')));
  if (!found) throw Error('Set UNIFIED_JAVA_HOME to JDK 25 (needed by the upstream sources).');
  return found;
}
export async function command(exe, args, { cwd = ROOT, log, timeoutMs = 15 * 60_000, env = {} } = {}) {
  fs.mkdirSync(path.dirname(log), { recursive: true });
  const output = fs.createWriteStream(log, { flags: 'a' });
  output.write(`\n> ${exe} ${args.join(' ')}\n`);
  return new Promise((resolve, reject) => {
    const child = spawn(exe, args, { cwd, env: { ...process.env, ...env }, windowsHide: true, stdio: ['ignore', 'pipe', 'pipe'] });
    child.stdout.pipe(output, { end: false }); child.stderr.pipe(output, { end: false });
    const timer = setTimeout(() => {
      output.write(`\nTIMEOUT after ${timeoutMs} ms\n`);
      if (process.platform === 'win32') spawn('taskkill.exe', ['/PID', String(child.pid), '/T', '/F'], { windowsHide: true });
      else child.kill('SIGTERM');
    }, timeoutMs);
    child.once('error', e => { clearTimeout(timer); output.end(); reject(e); });
    child.once('close', code => { clearTimeout(timer); output.end(); resolve(code ?? 1); });
  });
}
export async function download(url, dest, { hash, algorithm = 'sha256' } = {}) {
  if (fs.existsSync(dest)) {
    const bytes = fs.readFileSync(dest);
    if (!hash || createHash(algorithm).update(bytes).digest('hex') === hash) return dest;
    throw Error(`Cached file has the wrong hash: ${dest}`);
  }
  const response = await fetch(url, { headers: { 'User-Agent': 'OneClient-Unified-Source-Build/0.1' }, signal: AbortSignal.timeout(120_000) });
  if (!response.ok) throw Error(`HTTP ${response.status}: ${url}`);
  const bytes = Buffer.from(await response.arrayBuffer());
  if (hash && createHash(algorithm).update(bytes).digest('hex') !== hash) throw Error(`Checksum mismatch: ${url}`);
  fs.mkdirSync(path.dirname(dest), { recursive: true });
  fs.writeFileSync(dest, bytes); return dest;
}
