import path from 'node:path';

function compareVersions(left, right) {
  const a = left.split(/[.\-+_]/).map(x => /^\d+$/.test(x) ? Number(x) : 0);
  const b = right.split(/[.\-+_]/).map(x => /^\d+$/.test(x) ? Number(x) : 0);
  for (let i = 0; i < Math.max(a.length, b.length); i++) {
    const delta = (a[i] ?? 0) - (b[i] ?? 0);
    if (delta) return Math.sign(delta);
  }
  return 0;
}

/** Same artifact/version policy as the launcher's classpaths(): latest version, distinct classifiers. */
export function runtimeClasspath(entries) {
  const selected = new Map();
  const other = new Set();
  for (const entry of entries) {
    const normalized = entry.replaceAll('\\', '/');
    const marker = normalized.lastIndexOf('/libraries/');
    const parts = marker < 0 ? [] : normalized.slice(marker + 11).split('/');
    if (parts.length < 4) { other.add(entry); continue; }
    const [artifact, version, filename] = parts.slice(-3);
    const prefix = artifact + '-' + version;
    if (!filename.startsWith(prefix) || !filename.endsWith('.jar')) { other.add(entry); continue; }
    const classifier = filename.slice(prefix.length, -4);
    const key = parts.slice(0, -2).join('/') + classifier;
    const old = selected.get(key);
    if (!old || compareVersions(version, old.version) > 0) selected.set(key, {entry, version});
  }
  // The bundled ASM variants contain the same ClassReader as the split ASM artifact.
  if (selected.has('org/ow2/asm/asm')) {
    for (const key of ['org/ow2/asm/asm-all', 'org/ow2/asm/asm-debug-all', 'asm/asm-all', 'asm/asm-debug-all']) selected.delete(key);
  }
  return [...other, ...[...selected.values()].map(value => value.entry)];
}

export function normalizeRuntimeArguments(args) {
  const result = [...args];
  const index = result.findIndex(value => value === '-cp' || value === '-classpath' || value === '--class-path');
  if (index < 0 || !result[index + 1]) throw Error('Missing runtime classpath');
  result[index + 1] = runtimeClasspath(result[index + 1].split(path.delimiter)).join(path.delimiter);
  return result;
}
