import { readFile, mkdir, writeFile, rename } from 'node:fs/promises';
import { dirname } from 'node:path';
import { randomBytes } from 'node:crypto';

export class ConfigError extends Error {
  constructor(status, message) { super(message); this.status = status; }
}
const fail = (message, status = 422) => { throw new ConfigError(status, message); };
const object = value => value && typeof value === 'object' && !Array.isArray(value);
const id = value => typeof value === 'string' && /^[a-zA-Z0-9_.-]{1,80}$/.test(value) && !['__proto__', 'constructor', 'prototype'].includes(value);
const parts = ['MODULES', 'HUD', 'COSMETICS', 'KEYS', 'COLORS'];
const codePattern = /^TITANS-[A-Z0-9]{8}$/;
const keyPattern = /^key\.(keyboard|mouse)\.[a-z0-9._-]{1,64}$/;
function text(value, max, required = false) {
  if (typeof value !== 'string' || value.length > max || /[\x00-\x1f\x7f\u00a7]/.test(value) || required && !value.trim()) fail('Invalid config text');
  return value.trim();
}
function tree(value, depth = 0) {
  if (depth > 6) fail('Config nesting limit');
  if (value === null || typeof value === 'boolean') return value;
  if (typeof value === 'number') { if (!Number.isFinite(value) || Math.abs(value) > 1e12) fail('Invalid config number'); return value; }
  if (typeof value === 'string') return text(value, 256);
  if (Array.isArray(value)) { if (value.length > 2048) fail('Config array limit'); return value.map(v => tree(v, depth + 1)); }
  if (!object(value) || Object.keys(value).length > 64) fail('Invalid config value');
  return Object.fromEntries(Object.entries(value).map(([k, v]) => { if (!id(k)) fail('Invalid config key'); return [k, tree(v, depth + 1)]; }));
}
function typed(value, kind) {
  const number = v => typeof v === 'number' && Number.isFinite(v) && Math.abs(v) < 1e9;
  const string = v => typeof v === 'string';
  let valid = true;
  if (kind === 'BoolSetting') valid = typeof value === 'boolean';
  else if (kind === 'SliderSetting') valid = number(value) && Number.isInteger(value);
  else if (kind === 'RangeSetting') valid = Array.isArray(value) && value.length === 2 && value.every(v => number(v) && Number.isInteger(v));
  else if (kind === 'PositionSetting') valid = object(value) && ['start', 'center', 'end'].includes(value.horizontal) && ['start', 'center', 'end'].includes(value.vertical) && number(value.x) && number(value.y);
  else if (kind === 'HotbarSetting') valid = Array.isArray(value) && value.every(v => Number.isInteger(v) && v >= 1 && v <= 9);
  else if (['MultiSetting', 'BlockSetting', 'EntitySetting'].includes(kind)) valid = Array.isArray(value) && value.every(string);
  else if (kind === 'ColorSetting') valid = string(value) || Array.isArray(value) && value.length === 2 && value.every(string);
  else if (kind) valid = string(value);
  if (!valid) fail('Invalid setting type');
  return value;
}

/** Only bundled, non-text module settings are transferable. Unknown envelope fields are never persisted. */
export function cleanConfig(input, schema) {
  if (!object(input) || input.format !== 1 || input.minecraft !== '26.2' || input.version !== 2) fail('Config requires Minecraft 26.2 / format 1');
  if (!Array.isArray(input.parts) || !input.parts.length || input.parts.length > 5 || !input.parts.every(p => parts.includes(p)) || new Set(input.parts).size !== input.parts.length) fail('Invalid config sections');
  const result = { format: 1, version: 2, minecraft: '26.2', client: text(input.client ?? '', 80), parts: input.parts };
  if (input.parts.includes('COLORS') && input.colors != null) {
    if (!object(input.colors) || !['LIGHT', 'DARK'].includes(input.colors.theme) || !Number.isInteger(input.colors.accent) || input.colors.accent < 0 || input.colors.accent > 0xFFFFFF) fail('Invalid theme');
    result.colors = { theme: input.colors.theme, accent: input.colors.accent };
  }
  if (!object(input.modules) || Object.keys(input.modules).length > 512) fail('Invalid config modules');
  result.modules = {};
  for (const [name, value] of Object.entries(input.modules)) {
    if (!id(name) || !Object.hasOwn(schema, name) || !object(value)) fail('Unknown module');
    const descriptor = schema[name], selected = input.parts.includes(descriptor.part), keys = input.parts.includes('KEYS');
    const entry = {};
    if (selected) {
      if (typeof value.enabled !== 'boolean') fail('Invalid module toggle');
      entry.enabled = value.enabled;
    }
    if (!object(value.settings) || Object.keys(value.settings).length > 128) fail('Invalid module settings');
    entry.settings = {};
    for (const [setting, settingValue] of Object.entries(value.settings)) {
      const isKey = (descriptor.keys ?? []).includes(setting);
      if (!id(setting) || !(isKey ? keys : selected && descriptor.settings.includes(setting))) fail('Unknown or private setting');
      if (isKey && (typeof settingValue !== 'string' || !keyPattern.test(settingValue))) fail('Invalid setting key binding');
      entry.settings[setting] = tree(typed(settingValue, descriptor.types?.[setting]));
    }
    if (keys) {
      if (typeof value.key !== 'string' || !keyPattern.test(value.key) || typeof value.hold !== 'boolean') fail('Invalid key binding');
      entry.key = value.key; entry.hold = value.hold;
    }
    if (selected || keys) result.modules[name] = entry;
  }
  if (Buffer.byteLength(JSON.stringify(result)) > 240_000) fail('Config too large', 413);
  return result;
}
function meta(input) {
  if (!object(input) || !['public', 'private'].includes(input.visibility)) fail('Choose public or private');
  if (!Array.isArray(input.tags) || input.tags.length > 6) fail('At most six tags');
  return { name: text(input.name, 48, true), description: text(input.description ?? '', 400), tags: [...new Set(input.tags.map(tag => text(tag, 24, true)))], visibility: input.visibility };
}

export async function createConfigs({ file = null, schema, templates = [], now = Date.now, quota = () => 50 } = {}) {
  let data = { format: 1, entries: {} }, queue = Promise.resolve();
  if (!object(schema)) throw new Error('Missing config schema');
  if (file) {
    try {
      const raw = await readFile(file, 'utf8'); if (Buffer.byteLength(raw) > 128_000_000) throw new Error('Config database too large');
      const stored = JSON.parse(raw);
      if (stored.format !== 1 || !object(stored.entries) || Object.keys(stored.entries).length > 5000) throw new Error('Invalid config database');
      for (const [code, entry] of Object.entries(stored.entries)) {
        if (!codePattern.test(code) || !object(entry) || !/^[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}$/.test(entry.owner) || !/^[A-Za-z0-9_]{1,16}$/.test(entry.author) || !Number.isSafeInteger(entry.revision) || entry.revision < 1 || !Array.isArray(entry.history) || entry.history.length > 10 || !Number.isSafeInteger(entry.createdAt) || !Number.isSafeInteger(entry.updatedAt) || !Number.isSafeInteger(entry.downloads) || entry.downloads < 0) throw new Error('Invalid stored config');
        // Fail closed rather than destroying a database that this service version cannot read.
        meta(entry); cleanConfig(entry.config, schema);
        for (const revision of entry.history) { meta(revision); cleanConfig(revision.config, schema); }
      }
      data = stored;
    } catch (error) { if (error.code !== 'ENOENT') throw error; }
  }
  const official = new Map(templates.map((entry, i) => {
    const code = `TITANS-OFFIC00${i + 1}`;
    return [code, { ...meta({ ...entry, visibility: 'public' }), code, owner: null, author: 'Titans Development', official: true, revision: 1, createdAt: 1792627200000, updatedAt: 1792627200000, downloads: 0, config: cleanConfig(entry.config, schema), history: [] }];
  }));
  const attempts = new Map();
  const limit = owner => {
    const previous = attempts.get(owner), current = previous && now() - previous.at < 60_000 ? previous : { at: now(), count: 0 };
    if (++current.count > 20) fail('Too many config changes; retry in one minute', 429);
    attempts.set(owner, current);
    if (attempts.size > 10000) for (const [key, v] of attempts) if (now() - v.at >= 60_000) attempts.delete(key);
  };
  const mutate = change => {
    const operation = queue.then(async () => {
      const next = structuredClone(data), result = change(next);
      const raw = JSON.stringify(next); if (Buffer.byteLength(raw) > 120_000_000) fail('Config storage full', 503);
      if (file) { await mkdir(dirname(file), { recursive: true }); await writeFile(`${file}.tmp`, raw, { mode: 0o600 }); await rename(`${file}.tmp`, file); }
      data = next; return result;
    });
    queue = operation.catch(() => {}); return operation;
  };
  const find = (code, owner, state = data) => {
    if (!codePattern.test(code)) fail('Invalid config code', 400);
    const entry = state.entries[code] ?? official.get(code);
    if (!entry || entry.visibility !== 'public' && entry.owner !== owner) fail('Config unavailable', 404);
    return entry;
  };
  const summary = (code, entry, owner) => ({ code, name: entry.name, description: entry.description, tags: entry.tags, visibility: entry.visibility, author: entry.author, official: entry.official === true, mine: owner != null && entry.owner === owner, revision: entry.revision, createdAt: entry.createdAt, updatedAt: entry.updatedAt, downloads: entry.downloads, minecraft: entry.config.minecraft, client: entry.config.client, parts: entry.config.parts });
  return {
    list(input, owner = null) {
      if (!object(input) || !['public', 'mine'].includes(input.view) || input.view === 'mine' && !owner) fail('Authentication required', 401);
      const query = text(input.query ?? '', 80).toLowerCase(), offset = input.offset ?? 0, limit = input.limit ?? 20, sort = input.sort ?? 'updated';
      if (!Number.isInteger(offset) || offset < 0 || offset > 10000 || !Number.isInteger(limit) || limit < 1 || limit > 30 || !['updated', 'downloads', 'name'].includes(sort)) fail('Invalid config page', 400);
      const entries = [...Object.entries(data.entries), ...official].filter(([, e]) => (input.view === 'mine' ? e.owner === owner : e.visibility === 'public') && `${e.name} ${e.description} ${e.author} ${e.tags.join(' ')}`.toLowerCase().includes(query));
      entries.sort((a, b) => sort === 'name' ? a[1].name.localeCompare(b[1].name) : (sort === 'downloads' ? b[1].downloads - a[1].downloads : b[1].updatedAt - a[1].updatedAt) || a[0].localeCompare(b[0]));
      return { total: entries.length, entries: entries.slice(offset, offset + limit).map(([c, e]) => summary(c, e, owner)) };
    },
    read(code, owner) { const entry = find(code, owner); return { ...summary(code, entry, owner), config: structuredClone(entry.config) }; },
    identity(code,owner){return find(code,owner).owner;},
    async create(input, owner, author) {
      limit(owner); const metadata = meta(input), config = cleanConfig(input.config, schema);
      return mutate(next => {
        if (Object.values(next.entries).filter(e => e.owner === owner).length >= quota(owner) || Object.keys(next.entries).length >= 5000) fail('Cloud config limit reached', 409);
        let code; do { code = `TITANS-${randomBytes(6).toString('hex').slice(0, 8).toUpperCase()}`; } while (Object.hasOwn(next.entries, code) || official.has(code));
        const entry = { ...metadata, owner, author, revision: 1, createdAt: now(), updatedAt: now(), downloads: 0, config, history: [] };
        next.entries[code] = entry; return { ...summary(code, entry, owner), config: structuredClone(config) };
      });
    },
    async update(code, input, owner, author) {
      limit(owner); const metadata = meta(input), config = cleanConfig(input.config, schema);
      return mutate(next => {
        const entry = find(code, owner, next); if (entry.owner !== owner) fail('Config unavailable', 404);
        if (input.expectedRevision !== entry.revision) fail('Config changed on another device; refresh first', 409);
        const { history, ...previous } = entry;
        Object.assign(entry, metadata, { config, author, revision: entry.revision + 1, updatedAt: now(), history: [...history, previous].slice(-10) });
        return { ...summary(code, entry, owner), config: structuredClone(config) };
      });
    },
    async remove(code, input, owner) {
      limit(owner); return mutate(next => {
        const entry = find(code, owner, next); if (entry.owner !== owner) fail('Config unavailable', 404);
        if (input.expectedRevision !== entry.revision) fail('Config changed on another device; refresh first', 409);
        delete next.entries[code]; return { ok: true };
      });
    },
    history(code, owner) {
      const entry = find(code, owner); if (entry.owner !== owner) fail('Config unavailable', 404);
      return { entries: entry.history.map(e => summary(code, e, owner)).reverse() };
    },
    revision(code, revision, owner) {
      const entry = find(code, owner); if (entry.owner !== owner) fail('Config unavailable', 404);
      const found = entry.history.find(e => e.revision === revision); if (!found) fail('Revision unavailable', 404);
      return { ...summary(code, found, owner), config: structuredClone(found.config) };
    },
    async download(code, owner) {
      const entry = find(code, owner); if (entry.official || entry.owner === owner) return { ok: true };
      limit(owner); return mutate(next => { const e = find(code, owner, next); e.downloads++; return { ok: true }; });
    },
    flush: () => queue
  };
}
