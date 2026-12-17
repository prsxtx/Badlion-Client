import { createHash, randomBytes } from 'node:crypto';
import { mkdir, open, readdir, rename, rm, writeFile } from 'node:fs/promises';
import { join } from 'node:path';

const MAX_BYTES = 8 * 1024 * 1024;
const MAX_RECORD = 4096;
const ALPHABET = '0123456789ABCDEFGHJKMNPQRSTVWXYZ';
const VERSIONS = new Set(['1.8.9', '1.21.1', '1.21.10', '1.21.11', '26.1.2', '26.2', '26.3']);
const ID = /^[0123456789ABCDEFGHJKMNPQRSTVWXYZ]{8}$/;
const OWNER = /^[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}$/;

export class PrivateSyncError extends Error {
  constructor(status, message, revision) { super(message); this.status = status; this.revision = revision; }
}

function fail(status, message, revision) { throw new PrivateSyncError(status, message, revision); }
function validText(value, limit) { return typeof value === 'string' && value.length > 0 && value.length <= limit && !/[\u0000-\u001f\u007f]/u.test(value); }
function recordInput(request) {
  const header = request.headers['x-badlion-sync'];
  if (typeof header !== 'string' || header.length > MAX_RECORD || !/^[\w-]+$/u.test(header)) fail(400, 'Invalid snapshot metadata');
  let body;
  try { body = JSON.parse(Buffer.from(header, 'base64url').toString('utf8')); }
  catch { fail(400, 'Invalid snapshot metadata'); }
  const meta = body?.meta;
  if (!meta || !Number.isSafeInteger(meta.format) || meta.format < 1 || meta.kind !== 'one_client'
    || !VERSIONS.has(meta.mc_version) || !(meta.mc_loader === 'Fabric' || meta.mc_version === '1.8.9' && meta.mc_loader === 'Ornithe')
    || !validText(meta.name, 64) || !validText(body.device, 128) || !/^[a-f0-9]{128}$/u.test(meta.sha512)) fail(422, 'Invalid Badlion profile');
  if (!Number.isSafeInteger(meta.size) || meta.size < 1 || meta.size > MAX_BYTES) fail(413, 'Snapshot exceeds the size limit');
  if (request.headers['content-type'] !== 'application/octet-stream' || Number(request.headers['content-length']) !== meta.size) fail(400, 'Snapshot length does not match');
  return {
    meta: { format: meta.format, kind: meta.kind, mc_version: meta.mc_version, mc_loader: meta.mc_loader, name: meta.name, sha512: meta.sha512, size: meta.size },
    device: body.device,
  };
}

async function readRecord(file, withPayload = false) {
  let handle;
  try { handle = await open(file, 'r'); }
  catch (error) { if (error.code === 'ENOENT') return null; throw error; }
  try {
    const prefix = Buffer.alloc(4);
    if ((await handle.read(prefix, 0, 4, 0)).bytesRead !== 4) fail(500, 'Snapshot is unreadable');
    const length = prefix.readUInt32BE();
    if (length === 0 || length > MAX_RECORD) fail(500, 'Snapshot is unreadable');
    const header = Buffer.alloc(length);
    if ((await handle.read(header, 0, length, 4)).bytesRead !== length) fail(500, 'Snapshot is unreadable');
    const record = JSON.parse(header.toString('utf8'));
    if (!withPayload) return { record };
    const size = record.meta?.size;
    if (!Number.isSafeInteger(size) || size < 1 || size > MAX_BYTES) fail(500, 'Snapshot is unreadable');
    const payload = Buffer.alloc(size);
    if ((await handle.read(payload, 0, size, 4 + length)).bytesRead !== size
      || createHash('sha512').update(payload).digest('hex') !== record.meta.sha512) fail(500, 'Snapshot is unreadable');
    return { record, payload };
  } finally { await handle.close(); }
}

async function records(directory) {
  let names;
  try { names = await readdir(directory); }
  catch (error) { if (error.code === 'ENOENT') return []; throw error; }
  const output = [];
  for (const name of names.filter(name => name.endsWith('.snapshot') && ID.test(name.slice(0, -9)))) {
    const item = await readRecord(join(directory, name));
    if (item) output.push(item.record);
  }
  return output;
}

export function createPrivateSync(root, now) {
  let queued = Promise.resolve();
  let uploading = 0;
  const commit = action => {
    const result = queued.then(action);
    queued = result.catch(() => {});
    return result;
  };
  return async (request, response, owner, send) => {
    if (!root) fail(503, 'Private sync storage is unavailable');
    if (!OWNER.test(owner)) fail(401, 'Authentication required');
    const match = /^\/v1\/private-sync(?:\/([A-Z0-9]{8})(\/payload)?)?$/u.exec(request.url);
    if (!match || match[1] && !ID.test(match[1])) fail(404, 'Snapshot not found');
    const [, id, payloadPath] = match;
    const directory = join(root, owner);
    const file = id && join(directory, id + '.snapshot');
    if (request.method === 'GET') {
      if (!id) return send(response, 200, await records(directory));
      const item = await readRecord(file, Boolean(payloadPath));
      if (!item) fail(404, 'Snapshot not found');
      if (!payloadPath) return send(response, 200, item.record);
      response.writeHead(200, { 'Content-Type': 'application/octet-stream', 'Content-Length': item.payload.length, 'Cache-Control': 'no-store', 'X-Content-Type-Options': 'nosniff' });
      return response.end(item.payload);
    }
    if (payloadPath) fail(404, 'Snapshot not found');
    const ifMatch = request.headers['if-match'];
    const checkRevision = current => {
      if (ifMatch !== `"r${current.revision}"`) fail(412, 'Snapshot was changed on another device', current.revision);
    };
    if (request.method === 'DELETE' && id) return commit(async () => {
      const current = await readRecord(file);
      if (!current) fail(404, 'Snapshot not found');
      if (ifMatch) checkRevision(current.record);
      await rm(file);
      return send(response, 200, { ok: true });
    });
    if (!(request.method === 'POST' && !id || request.method === 'PUT' && id)) fail(405, 'Unsupported method');
    if (uploading >= 4) fail(429, 'Private sync is busy');
    uploading++;
    try {
      const { meta, device } = recordInput(request);
      const chunks = [];
      let bytes = 0;
      for await (const chunk of request) {
        bytes += chunk.length;
        if (bytes > meta.size) fail(413, 'Snapshot exceeds the declared size');
        chunks.push(chunk);
      }
      const body = Buffer.concat(chunks, bytes);
      if (bytes !== meta.size || createHash('sha512').update(body).digest('hex') !== meta.sha512) fail(422, 'Snapshot checksum mismatch');
      return await commit(async () => {
        const current = id ? (await readRecord(file))?.record : null;
        if (id && !current) fail(404, 'Snapshot not found');
        if (current) {
          checkRevision(current);
          if (current.meta.mc_version !== meta.mc_version || current.meta.mc_loader !== meta.mc_loader) fail(422, 'Snapshot belongs to another version');
        } else {
          const existing = await records(directory);
          if (existing.some(record => record.meta.mc_version === meta.mc_version && record.meta.mc_loader === meta.mc_loader)) fail(409, 'This version already has a snapshot');
          if (existing.length >= 8) fail(413, 'Account snapshot limit reached');
        }
        const code = id ?? Array.from(randomBytes(8), byte => ALPHABET[byte & 31]).join('');
        const record = { id: code, revision: (current?.revision ?? 0) + 1, meta, provisioned: true, updated_at: new Date(now()).toISOString(), updated_by: device, deleted: false };
        await mkdir(directory, { recursive: true, mode: 0o700 });
        const target = join(directory, code + '.snapshot');
        if (!id && await readRecord(target)) fail(409, 'Retry creating the snapshot');
        const header = Buffer.from(JSON.stringify(record));
        const prefix = Buffer.alloc(4);
        prefix.writeUInt32BE(header.length);
        const staging = target + '.' + randomBytes(8).toString('hex') + '.tmp';
        try {
          await writeFile(staging, Buffer.concat([prefix, header, body]), { mode: 0o600, flag: 'wx' });
          await rename(staging, target);
        } finally { await rm(staging, { force: true }); }
        return send(response, id ? 200 : 201, record);
      });
    } finally { uploading--; }
  };
}
