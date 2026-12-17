import { canUseStaffCosmetics } from './ranks.mjs';
import { readFile } from 'node:fs/promises';
import { resolve } from 'node:path';
import { createHash } from 'node:crypto';

export const isStaffCosmetic = id => typeof id === 'string' && id.startsWith('staff/');
export const staffCosmeticId = id => typeof id === 'string' && /^staff\/(photo|art)_\d{3}$/.test(id);
export const staffRank = value => canUseStaffCosmetics(value?.rank);
export class StaffCosmeticsError extends Error {
  constructor(status, message) { super(message); this.status = status; }
}
export function publicStaffSelection(selection) {
  if (!selection) return selection;
  const clean = { ...selection };
  for (const kind of ['cape', 'shield']) if (isStaffCosmetic(clean[kind])) clean[kind] = null;
  if (clean.sizes) clean.sizes = Object.fromEntries(Object.entries(clean.sizes).filter(([key]) => !key.includes(':staff/')));
  return clean;
}

/** Private images live outside the web root and are never returned by public profile routes. */
export async function createStaffCosmetics({ directory, rank, readProfile, now }) {
  const entries = new Map();
  if (directory) {
    const manifest = JSON.parse(await readFile(resolve(directory, 'catalog.json'), 'utf8'));
    if (manifest.format !== 1 || !Array.isArray(manifest.entries) || manifest.entries.length > 256) throw new Error('Invalid private cosmetics catalog');
    for (const entry of manifest.entries) {
      if (!['cape', 'shield'].includes(entry.kind) || !staffCosmeticId(entry.id)
          || typeof entry.label !== 'string' || entry.label.length > 64) throw new Error('Invalid private cosmetic');
      const key = `${entry.kind}:${entry.id}`;
      if (entries.has(key)) throw new Error('Duplicate private cosmetic');
      const images = {};
      for (const part of ['texture', 'preview']) {
        const asset = entry[part];
        if (!asset || !/^[a-z0-9_-]+\.png$/.test(asset.file) || !/^[a-f0-9]{64}$/.test(asset.sha256)) throw new Error('Invalid private asset');
        const bytes = await readFile(resolve(directory, asset.file));
        if (bytes.length > 320_000 || !bytes.subarray(0, 8).equals(Buffer.from('89504e470d0a1a0a', 'hex'))
            || createHash('sha256').update(bytes).digest('hex') !== asset.sha256) throw new Error('Private asset checksum mismatch');
        images[part] = { png: bytes.toString('base64'), sha256: asset.sha256 };
      }
      entries.set(key, { kind: entry.kind, id: entry.id, label: entry.label, images });
    }
  }
  const allowed = owner => staffRank(rank(owner));
  return {
    validate(owner, selection) {
      for (const kind of ['cape', 'shield']) if (isStaffCosmetic(selection[kind]) &&
          (!allowed(owner) || !entries.has(`${kind}:${selection[kind]}`))) throw new StaffCosmeticsError(403, 'Private cosmetics access required');
    },
    exchange(owner, body) {
      if (!allowed(owner)) throw new StaffCosmeticsError(403, 'Private cosmetics access required');
      if (body?.action === 'catalog') return { entries: [...entries.values()].map(({ kind, id, label }) => ({ kind, id, label })), validForSeconds: 25 };
      if (body?.action === 'asset') {
        const entry = entries.get(`${body.kind}:${body.id}`);
        if (!entry || !['texture', 'preview'].includes(body.part)) throw new StaffCosmeticsError(404, 'Private cosmetic unavailable');
        return { ...entry.images[body.part], kind: entry.kind, id: entry.id, validForSeconds: 25 };
      }
      if (body?.action === 'profiles') {
        if (!Array.isArray(body.uuids) || body.uuids.length > 128 || body.uuids.some(id => typeof id !== 'string' || !/^[a-f0-9-]{36}$/.test(id))) throw new StaffCosmeticsError(400, 'Invalid player roster');
        const profiles = {};
        for (const id of new Set(body.uuids)) {
          const profile = readProfile(id);
          if (!allowed(id) || !profile || now() - profile.updatedAt > 120_000) continue;
          const look = {};
          for (const kind of ['cape', 'shield']) if (entries.has(`${kind}:${profile[kind]}`)) look[kind] = profile[kind];
          if (Object.keys(look).length) profiles[id] = look;
        }
        return { profiles, validForSeconds: 25 };
      }
      throw new StaffCosmeticsError(400, 'Unknown private cosmetics action');
    },
  };
}
