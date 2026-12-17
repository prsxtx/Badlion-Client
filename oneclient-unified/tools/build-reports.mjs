import fs from 'node:fs';
import path from 'node:path';
import { ROOT, readJson, walk } from './common.mjs';

/** Separate retries augment the full build; a failed retry cannot erase a successful output. */
export function successfulBuilds(minecraft) {
  const reports = walk(path.join(ROOT, 'build')).filter(f => /source-builds[^/\\]*\.json$/.test(f))
    .sort((a, b) => fs.statSync(a).mtimeMs - fs.statSync(b).mtimeMs);
  const result = new Map();
  for (const reportFile of reports) {
    for (const entry of readJson(reportFile)) {
      if (entry.status !== 'built' || !entry.artifacts[minecraft]?.length) continue;
      const files = entry.artifacts[minecraft];
      if (files.every(f => fs.existsSync(f))) result.set(entry.name, { files, reportFile });
    }
  }
  return result;
}
