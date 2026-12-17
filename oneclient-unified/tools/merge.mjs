import fs from 'node:fs';
import path from 'node:path';
import { createHash } from 'node:crypto';
import { unzipSync, zipSync, strToU8, strFromU8 } from 'fflate';
import { sha256 } from './common.mjs';
import { displayText, brandTranslations } from './display-branding.mjs';

const reviewedDuplicates = JSON.parse(fs.readFileSync(new URL('../config/reviewed-class-duplicates.json', import.meta.url), 'utf8'));
// Modern values are read from version.json in the official, checksum-verified client JARs.
const packFormats = JSON.parse(fs.readFileSync(new URL('../config/resource-pack-formats.json', import.meta.url), 'utf8'));
const branding = JSON.parse(fs.readFileSync(new URL('../branding/branding.json', import.meta.url), 'utf8'));

export const MOD_ID = 'oneclient_unified';
const JSON_BYTES = value => strToU8(JSON.stringify(value, null, 2) + '\n');
export function safePath(name) {
  if (!name || name.startsWith('/') || name.includes('\\') || name.split('/').includes('..') || /^[A-Za-z]:/.test(name)) throw Error(`Unsafe archive path: ${name}`);
  return name;
}
export function mergeConstraints(values) {
  let alternatives = [''];
  for (const raw of values) {
    const parts = (Array.isArray(raw) ? raw : [raw]).flatMap(v => String(v).split('||')).map(s => s.trim()).filter(s => s && s !== '*');
    if (!parts.length) continue;
    alternatives = [...new Set(alternatives.flatMap(left => parts.map(right => [left, right].filter(Boolean).join(' '))))];
    if (alternatives.length > 256) throw Error('Dependency constraint intersection is too complex');
  }
  return alternatives.length === 1 ? alternatives[0] || '*' : alternatives;
}

export function mergeAccess(files) {
  if (!files.length) return null;
  let namespace = null, awVersion = 1, ctVersion = 0;
  const bodies = [];
  for (const { name, bytes } of files) {
    const lines = strFromU8(bytes).split(/\r?\n/);
    const header = /^(accessWidener|classTweaker)\s+v(\d+)\s+(\S+)$/.exec(lines.shift().replace(/^\uFEFF/, '').trim());
    if (!header) throw Error(`Unsupported class access header: ${name}`);
    if (namespace && namespace !== header[3]) throw Error(`Mixed class access namespaces: ${namespace} and ${header[3]}`);
    namespace = header[3];
    if (header[1] === 'classTweaker') ctVersion = Math.max(ctVersion, Number(header[2]));
    else awVersion = Math.max(awVersion, Number(header[2]));
    bodies.push(`# Integrated rules from ${name}`, ...lines);
  }
  const type = ctVersion ? 'classTweaker' : 'accessWidener';
  return strToU8(`${type} v${ctVersion || awVersion} ${namespace}\n${bodies.join('\n')}\n`);
}

function compareVersions(a, b) {
  const fields = value => String(value).split('+')[0].split(/[.\-]/).map(s => /^\d+$/.test(s) ? Number(s) : s);
  const aa = fields(a), bb = fields(b);
  for (let i = 0; i < Math.max(aa.length, bb.length); i++) {
    const left = aa[i] ?? 0, right = bb[i] ?? 0;
    if (left === right) continue;
    if (typeof left === typeof right) return left < right ? -1 : 1;
    return typeof left === 'number' ? 1 : -1;
  }
  return 0;
}

export function mergeJars(inputs, { minecraft, loader, runtimeBytes, buildVersion = '0.1.0', upstreams = [] }) {
  const candidates = [];
  function visit(bytes, source, depth = 0) {
    if (depth > 16) throw Error(`Nested dependency depth exceeded: ${source}`);
    const entries = unzipSync(bytes);
    Object.keys(entries).forEach(safePath);
    const metadataBytes = entries['fabric.mod.json'];
    const metadata = metadataBytes ? JSON.parse(strFromU8(metadataBytes)) : null;
    if (metadata && !metadata.id) throw Error(`Mod descriptor has no ID: ${source}`);
    const nested = new Set();
    for (const jar of metadata?.jars ?? []) {
      safePath(jar.file); nested.add(jar.file);
      if (!entries[jar.file]) throw Error(`Missing nested library ${jar.file} in ${source}`);
      visit(entries[jar.file], `${source}!/${jar.file}`, depth + 1);
    }
    for (const name of Object.keys(entries)) if (name.endsWith('.jar') && !nested.has(name)) {
      if (name === 'META-INF/oneconfig/modmenu-api-shim.jar') {
        const shim = unzipSync(entries[name]);
        const prefix = 'META-INF/oneclient-unified/modmenu-shim/';
        const index = [];
        for (const [resource, content] of Object.entries(shim)) {
          safePath(resource);
          if (resource.endsWith('/') || resource === 'META-INF/MANIFEST.MF') continue;
          if (resource.endsWith('.jar') || /(^|\/)(fabric|quilt|ornithe)\.mod\.json$/.test(resource)) throw Error('The Mod Menu API shim unexpectedly contains a mod or nested JAR');
          entries[prefix + resource] = content; index.push(resource);
        }
        entries[prefix + 'index.txt'] = strToU8(index.sort().join('\n') + '\n');
        delete entries[name];
        continue;
      }
      // A binary used as a runtime payload cannot safely be flattened as a Java library.
      throw Error(`Undeclared embedded JAR requires explicit integration: ${source}!/${name}`);
    }
    const contentHash = sha256(strToU8(Object.keys(entries).filter(n => !n.endsWith('/')).sort().map(n => `${n}\0${sha256(entries[n])}`).join('\n')));
    candidates.push({ source, metadata, entries, nested, sha256: sha256(bytes), contentHash, direct: depth === 0 });
  }
  for (const input of inputs) visit(input.bytes, input.source);

  const byId = new Map();
  const plain = [];
  for (const candidate of candidates) {
    if (!candidate.metadata) { plain.push(candidate); continue; }
    const key = candidate.metadata.id;
    const old = byId.get(key);
    if (!old) byId.set(key, candidate);
    else if (old.sha256 === candidate.sha256 || old.contentHash === candidate.contentHash) continue;
    else if (old.metadata.version === candidate.metadata.version) throw Error(`Different binaries claim ${key} ${old.metadata.version}`);
    else if (old.direct && candidate.direct) throw Error(`Two direct source outputs provide ${key}`);
    else if (candidate.direct || (!old.direct && compareVersions(candidate.metadata.version, old.metadata.version) > 0)) byId.set(key, candidate);
  }
  const chosen = [...byId.values(), ...plain];
  // Initialize dependencies before features that consume them.
  const ordered = [], visited = new Set(), pending = new Set();
  function order(candidate) {
    const id = candidate.metadata?.id ?? candidate.source;
    if (visited.has(id)) return;
    if (pending.has(id)) throw Error(`Cyclic integrated mod dependencies at ${id}`);
    pending.add(id);
    for (const dependency of Object.keys(candidate.metadata?.depends ?? {})) {
      const found = byId.get(dependency) || chosen.find(c => c.metadata?.provides?.includes(dependency));
      if (found) order(found);
    }
    pending.delete(id); visited.add(id); ordered.push(candidate);
  }
  chosen.forEach(order);

  const output = {}, origins = new Map(), services = new Map(), access = [], components = [], conflicts = [], resolvedDuplicates = [], metadataVariants = [], packMetadata = [], omittedEntrypoints = [], nativeHashes = new Map();
  const provides = new Set(), entrypoints = {}, languageAdapters = {}, registryEntries = {}, dependencySets = new Map();
  const externals = { depends: {}, recommends: {}, suggests: {}, conflicts: {}, breaks: {} };
  const mixins = [], authors = new Map(), licenses = new Set();
  for (const candidate of chosen) {
    if (candidate.metadata) {
      provides.add(candidate.metadata.id);
      for (const alias of candidate.metadata.provides ?? []) provides.add(alias);
    }
  }
  function put(name, bytes, source) {
    safePath(name);
    const old = output[name];
    if (!old) { output[name] = bytes; origins.set(name, source); return; }
    if (sha256(old) === sha256(bytes)) return;
    if (name === 'META-INF/io.netty.versions.properties') {
      const properties = new Map();
      for (const content of [old, bytes]) for (const line of strFromU8(content).split(/\r?\n/)) {
        if (!line.trim() || /^\s*[#!]/.test(line)) continue;
        const parsed = /^([^=\s:]+)\s*=\s*(.*)$/.exec(line);
        if (!parsed) throw Error(`Unsupported Netty version property: ${line}`);
        if (properties.has(parsed[1]) && properties.get(parsed[1]) !== parsed[2]) {
          // Native classifiers are built separately. These keys are diagnostic build provenance,
          // not a version selection mechanism. Keep a deterministic representative and all originals.
          if (/\.(buildDate|commitDate|shortCommitHash|longCommitHash|repoStatus)$/.test(parsed[1])) {
            metadataVariants.push({path: name, key: parsed[1], representative: properties.get(parsed[1]), variant: parsed[2], source}); continue;
          }
          throw Error(`Contradictory Netty version property ${parsed[1]}`);
        }
        properties.set(parsed[1], parsed[2]);
      }
      output[name] = strToU8([...properties].sort(([a], [b]) => a.localeCompare(b)).map(([k, v]) => `${k}=${v}`).join('\n') + '\n'); return;
    }
    const reviewed = reviewedDuplicates[name];
    if (reviewed) {
      const firstHash = sha256(old), secondHash = sha256(bytes);
      const accepted = new Set([reviewed.preferred, ...reviewed.equivalent]);
      if (accepted.has(firstHash) && accepted.has(secondHash)) {
        resolvedDuplicates.push({ path: name, first: origins.get(name), second: source, firstHash, secondHash, selected: reviewed.preferred, reason: reviewed.reason });
        if (secondHash === reviewed.preferred) { output[name] = bytes; origins.set(name, source); }
        return;
      }
    }
    if (/^META-INF\/services\//.test(name)) {
      const lines = services.get(name) ?? new Set(strFromU8(old).split(/\r?\n/));
      strFromU8(bytes).split(/\r?\n/).forEach(line => lines.add(line));
      services.set(name, lines); output[name] = strToU8([...lines].filter(Boolean).sort().join('\n') + '\n'); return;
    }
    conflicts.push({ path: name, first: origins.get(name), second: source });
  }
  for (const candidate of ordered) {
    const metadata = candidate.metadata ? structuredClone(candidate.metadata) : null;
    const owner = metadata?.id ?? `library-${candidate.sha256.slice(0, 12)}`;
    if (metadata) {
      if (minecraft === '1.8.9') {
        // These source classes are deliberately excluded by their upstream legacy builds.
        for (const [component, key] of [['oneconfig', 'modmenu'], ['polyplus', 'voicechat']]) if (owner === component && metadata.entrypoints?.[key]
          && metadata.entrypoints[key].every(d => !candidate.entries[(typeof d === 'string' ? d : d.value).split('::')[0].replaceAll('.', '/') + '.class'])) {
          omittedEntrypoints.push({component, key, definitions: metadata.entrypoints[key], reason: 'Upstream excludes this modern-only integration from the 1.8.9 source set'});
          delete metadata.entrypoints[key];
        }
      }
      if (metadata.accessWidener) {
        const bytes = candidate.entries[metadata.accessWidener];
        if (!bytes) throw Error(`Missing access rules: ${owner}/${metadata.accessWidener}`);
        access.push({ name: `${owner}/${metadata.accessWidener}`, bytes });
      }
      for (const [key, values] of Object.entries(metadata.entrypoints ?? {})) {
        for (const definition of values) {
          const adapter = typeof definition === 'string' ? 'default' : definition.adapter || 'default';
          const value = typeof definition === 'string' ? definition : definition.value;
          const id = `entry-${Object.keys(registryEntries).length}`;
          registryEntries[id] = { component: owner, key, adapter, value };
          (entrypoints[key] ??= []).push({ adapter: 'oneclient-unified', value: id });
        }
      }
      for (const [key, value] of Object.entries(metadata.languageAdapters ?? {})) {
        if (languageAdapters[key] && languageAdapters[key] !== value) throw Error(`Conflicting language adapter ${key}`);
        languageAdapters[key] = value;
      }
      for (const mixin of metadata.mixins ?? []) if (!mixins.some(m => JSON.stringify(m) === JSON.stringify(mixin))) mixins.push(mixin);
      for (const author of metadata.authors ?? []) authors.set(JSON.stringify(author), author);
      for (const license of Array.isArray(metadata.license) ? metadata.license : metadata.license ? [metadata.license] : []) licenses.add(license);
      for (const kind of Object.keys(externals)) for (const [id, constraint] of Object.entries(metadata[kind] ?? {})) {
        if (provides.has(id)) continue;
        const key = `${kind}/${id}`;
        const constraints = dependencySets.get(key) ?? []; constraints.push(constraint); dependencySets.set(key, constraints);
      }
    }
    for (const [name, bytes] of Object.entries(candidate.entries)) {
      if (name.endsWith('/') || candidate.nested.has(name)) continue;
      if (['fabric.mod.json', 'quilt.mod.json', 'ornithe.mod.json', 'META-INF/MANIFEST.MF', 'META-INF/INDEX.LIST'].includes(name)) continue;
      if (/(^|\/)module-info\.class$/.test(name) || /^META-INF\/[^/]+\.(SF|RSA|DSA|EC)$/i.test(name)) continue;
      if (name === metadata?.accessWidener) continue;
      if (/\.dylib\.sha1$/.test(name)) {
        const values = nativeHashes.get(name) ?? []; values.push({bytes, source: candidate.source}); nativeHashes.set(name, values); continue;
      }
      if (name === 'META-INF/io.netty.versions.properties') put(`META-INF/oneclient-unified/library-metadata/${owner}/netty-versions.properties`, bytes, candidate.source);
      if (name === 'mcmod.info') { put(`META-INF/oneclient-unified/original-descriptors/${owner}/mcmod.info`, bytes, candidate.source); continue; }
      if (name === 'pack.mcmeta') {
        const original = JSON.parse(strFromU8(bytes));
        if (Object.keys(original).some(key => key !== 'pack')) throw Error(`Resource-pack overlays/filter rules require explicit integration: ${owner}`);
        packMetadata.push(original);
        put(`META-INF/oneclient-unified/original-descriptors/${owner}/pack.mcmeta`, bytes, candidate.source); continue;
      }
      if (/(^|\/)(LICENSE[^/]*|COPYING[^/]*|NOTICE[^/]*)$/i.test(name)) { put(`META-INF/licenses/${owner}/${name}`, bytes, candidate.source); continue; }
      if (/^META-INF\/[^/]+\.kotlin_module$/.test(name)) { put(`META-INF/${owner}-${path.posix.basename(name)}`, bytes, candidate.source); continue; }
      const icons = metadata?.icon && typeof metadata.icon === 'object' ? Object.values(metadata.icon) : metadata?.icon ? [metadata.icon] : [];
      if (icons.includes(name)) {
        const target = `assets/${MOD_ID}/components/${owner}/${name}`;
        put(target, bytes, candidate.source);
        if (typeof metadata.icon === 'string') metadata.icon = target;
        else for (const size of Object.keys(metadata.icon)) if (metadata.icon[size] === name) metadata.icon[size] = target;
        continue;
      }
      put(name, bytes, candidate.source);
    }
    if (metadata) components.push(metadata);
  }
  for (const [name, values] of nativeHashes) {
    const native = output[name.slice(0, -5)] ?? (name.startsWith('META-INF/') ? output[name.slice('META-INF/'.length, -5)] : null);
    if (native) {
      const expected = createHash('sha1').update(native).digest('hex');
      const matching = values.find(v => strFromU8(v.bytes).trim() === expected);
      if (!matching) throw Error(`No declared SHA-1 matches the integrated native library ${name}`);
      put(name, matching.bytes, matching.source);
    } else for (const {bytes, source} of values) put(name, bytes, source);
  }
  for (const [key, constraints] of dependencySets) {
    const slash = key.indexOf('/'), kind = key.slice(0, slash), id = key.slice(slash + 1);
    // A break is a union of forbidden versions; a requirement is an intersection.
    externals[kind][id] = ['breaks', 'conflicts'].includes(kind) ? [...new Set(constraints.flat())] : mergeConstraints(constraints);
  }
  if (conflicts.length) {
    const error = Error(`Conflicting class/resource definitions (${conflicts.length}): ${conflicts.slice(0, 10).map(c => c.path).join(', ')}`);
    error.conflicts = conflicts; throw error;
  }
  for (const [name, bytes] of Object.entries(unzipSync(runtimeBytes))) if (!name.endsWith('/') && name !== 'META-INF/MANIFEST.MF') put(name, bytes, 'unified-runtime');
  if (conflicts.length) throw Error(`Runtime class collision: ${conflicts[0].path}`);
  if (resolvedDuplicates.some(r => r.path === 'net/hypixel/data/rank/PlayerRank.class')) {
    for (const [name, bytes] of Object.entries(output)) if (name.endsWith('.class') && name !== 'net/hypixel/data/rank/PlayerRank.class'
      && Buffer.from(bytes).includes(Buffer.from('GAME_MASTER'))) throw Error(`Hypixel 0.2.0 alignment needs a legacy rank compatibility adapter for ${name}`);
  }
  const mergedAccess = mergeAccess(access);
  if (mergedAccess) output[`${MOD_ID}.classtweaker`] = mergedAccess;
  if (packMetadata.length) {
    const format = packFormats[minecraft];
    if (!format) throw Error(`No reviewed resource pack format for Minecraft ${minecraft}`);
    output['pack.mcmeta'] = JSON_BYTES({ pack: { description: `${branding.clientName} resources`, ...format } });
  }
  // OneConfig is the public compatibility baseline for mods depending on its alias.
  const baseline = components.find(c => c.id === 'oneconfig')?.version?.split('+')[0] ?? '0.1.0';
  const descriptor = {
    schemaVersion: 1, id: MOD_ID, version: `${baseline}+unified.${buildVersion}.mc.${minecraft}`,
    name: branding.clientName, description: 'Badlion Client features, cosmetics and settings.',
    icon: 'assets/badlion_client/logo.png',
    environment: 'client', provides: [...provides].sort(), authors: [...authors.values()], license: [...licenses].sort(),
    entrypoints, languageAdapters: { ...languageAdapters, 'oneclient-unified': 'org.oneclient.unified.runtime.UnifiedLanguageAdapter' }, mixins,
    ...Object.fromEntries(Object.entries(externals).filter(([, value]) => Object.keys(value).length)),
    custom: { 'oneclient-unified': { minecraft, loader, buildVersion, components: components.map(c => ({ id: c.id, version: c.version })) } },
  };
  descriptor.depends = { ...descriptor.depends, minecraft };
  if (mergedAccess) descriptor.accessWidener = `${MOD_ID}.classtweaker`;
  output['fabric.mod.json'] = JSON_BYTES(descriptor);
  output['assets/badlion_client/logo.png'] = fs.readFileSync(new URL('../branding/logo.png', import.meta.url));
  for (const component of components) {
    for (const field of ['name', 'description']) if (typeof component[field] === 'string') component[field] = displayText(component[field]);
  }
  for (const [name, bytes] of Object.entries(output)) {
    if (name.startsWith('assets/') && (name.endsWith('.lang') || /\/lang\/[^/]+\.json$/.test(name))) output[name] = brandTranslations(name, bytes);
  }
  output['META-INF/oneclient-unified/components.json'] = JSON_BYTES({ components, entrypoints: registryEntries, languageAdapters });
  output['META-INF/oneclient-unified/upstreams.json'] = JSON_BYTES(upstreams);
  output['META-INF/MANIFEST.MF'] = strToU8('Manifest-Version: 1.0\r\nMulti-Release: true\r\n\r\n');
  for (const mixin of mixins) {
    const name = typeof mixin === 'string' ? mixin : mixin.config;
    if (!output[name]) throw Error(`Missing merged mixin configuration ${name}`);
  }
  return { bytes: zipSync(output, { level: 6, mtime: new Date('2026-01-01T00:00:00Z') }), descriptor,
    report: { minecraft, loader, branding, components: components.map(c => ({ id: c.id, version: c.version })), directInputs: inputs.map(i => ({ source: i.source, sha256: sha256(i.bytes) })),
      outputEntries: Object.keys(output).length, nestedJars: Object.keys(output).filter(n => n.endsWith('.jar')), resolvedDuplicates, metadataVariants, omittedEntrypoints, sourceIntegrated: true } };
}
