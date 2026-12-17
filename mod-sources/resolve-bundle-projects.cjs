const fs = require('node:fs');
const path = require('node:path');
const root = path.join(__dirname, 'metadata', 'launcher-bundles');
const read = name => JSON.parse(fs.readFileSync(path.join(root, name), 'utf8').replace(/^\uFEFF/, ''));
async function main() {
  const ids = [...new Set(read('mod-files.json').map(f => f.project_id).filter(Boolean))];
  const batches = [];
  for (let i = 0; i < ids.length; i += 80) batches.push(ids.slice(i, i + 80));
  const projects = (await Promise.all(batches.map(async batch => {
    const url = new URL('https://api.modrinth.com/v2/projects');
    url.searchParams.set('ids', JSON.stringify(batch));
    const response = await fetch(url, { headers: { 'User-Agent': 'OneClient-Source-Inventory/1.0' }, signal: AbortSignal.timeout(60000) });
    if (!response.ok) throw new Error(`Modrinth returned HTTP ${response.status}`);
    return response.json();
  }))).flat();
  fs.writeFileSync(path.join(root, 'modrinth-projects.json'), JSON.stringify(projects, null, 2));
  const missing = ids.filter(id => !projects.some(p => p.id === id));
  console.log(`Resolved ${projects.length}/${ids.length} Modrinth projects; missing: ${JSON.stringify(missing)}`);
  for (const p of projects.filter(p => /github\.com\/(?:polyfrost|w-overflow)\//i.test(p.source_url ?? '')).sort((a, b) => a.title.localeCompare(b.title))) {
    console.log(`${p.title} | ${p.id} | ${p.source_url}`);
  }
  if (missing.length) process.exitCode = 1;
}
main().catch(e => { console.error(e); process.exitCode = 1; });
