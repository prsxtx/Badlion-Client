const fs = require('node:fs');
const path = require('node:path');
const root = path.join(__dirname, 'metadata', 'launcher-bundles');
const read = (dir, name) => JSON.parse(fs.readFileSync(path.join(dir, name), 'utf8').replace(/^\uFEFF/, ''));
const files = read(root, 'mod-files.json');
const projects = new Map(read(root, 'modrinth-projects.json').map(p => [p.id, p]));
const downloaded = read(path.join(__dirname, 'metadata'), 'download-results.json');
const aliases = new Map([['polyfrost/fullbright', read(root, 'fullbright-canonical-repository.json').full_name]]);
const selected = new Map();
const inventory = [];
for (const file of files) {
  const project = projects.get(file.project_id);
  const sourceUrl = project?.source_url || file.source_repo;
  let owner = null, repo = null, branch = null, fullName = null;
  if (sourceUrl) {
    try {
      const u = new URL(sourceUrl);
      const parts = u.pathname.split('/').filter(Boolean);
      if (u.hostname === 'github.com' && parts.length >= 2) {
        [owner, repo] = parts;
        fullName = `${owner}/${repo.replace(/\.git$/, '')}`;
        if (parts[2] === 'tree' && parts[3]) branch = decodeURIComponent(parts[3]);
        fullName = aliases.get(fullName.toLowerCase()) || fullName;
      }
    } catch {}
  }
  const isPolyfrost = /^polyfrost\//i.test(fullName ?? '');
  const entry = {
    ...file,
    project_title: project?.title || file.display_name || file.id || path.posix.basename(file.path),
    project_slug: project?.slug || null,
    source_url: sourceUrl || null,
    source_repository: fullName,
    source_branch: branch,
    selected_polyfrost: isPolyfrost,
  };
  inventory.push(entry);
  if (!isPolyfrost) continue;
  const key = fullName.toLowerCase();
  if (!selected.has(key)) {
    const existing = downloaded.find(r => r.full_name.toLowerCase() === key && ['downloaded', 'present'].includes(r.status));
    selected.set(key, {
      name: fullName.split('/')[1], full_name: fullName,
      url: `https://github.com/${fullName}`, source_path: existing?.path ?? null,
      branch: branch || existing?.branch || null,
      previous_branch: existing?.branch ?? null,
      project_titles: [], project_ids: [], occurrences: [],
    });
  }
  const item = selected.get(key);
  if (branch && item.branch !== branch) {
    if (item.explicit_branch && item.explicit_branch !== branch) throw Error(`Multiple explicit branches for ${fullName}`);
    item.branch = branch;
  }
  if (branch) item.explicit_branch = branch;
  if (!item.project_titles.includes(entry.project_title)) item.project_titles.push(entry.project_title);
  if (file.project_id && !item.project_ids.includes(file.project_id)) item.project_ids.push(file.project_id);
  item.occurrences.push({
    mc_version: file.mc_version, loader: file.loader, category: file.category,
    bundle_name: file.bundle_name, path: file.path, sha1: file.sha1,
    bundle_enabled: file.bundle_enabled, file_enabled: file.file_enabled,
    hidden: file.hidden, file_type: file.file_type,
  });
}
const selection = [...selected.values()].sort((a, b) => a.name.localeCompare(b.name));
fs.writeFileSync(path.join(root, 'all-bundle-mods.json'), JSON.stringify(inventory, null, 2));
fs.writeFileSync(path.join(root, 'polyfrost-selection.json'), JSON.stringify(selection, null, 2));
console.log(`Exact selection: ${selection.length} Polyfrost source repositories.`);
for (const r of selection) console.log(`${r.full_name} | ${r.branch} | ${[...new Set(r.occurrences.map(o => o.mc_version))].join(', ')} | ${r.source_path ? 'already downloaded' : 'missing'}`);
const known = new Set(selection.map(r => r.full_name.toLowerCase()));
const excluded = downloaded.filter(r => !known.has(r.full_name.toLowerCase()));
fs.writeFileSync(path.join(root, 'excluded-previous-repositories.json'), JSON.stringify(excluded, null, 2));
console.log(`Earlier selection: ${downloaded.length} entries; ${excluded.length} do not match a standalone mod in the current bundles.`);
