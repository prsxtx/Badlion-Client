import { createHash, createHmac, randomUUID, timingSafeEqual } from 'node:crypto';
import { mkdir, readFile, rename, stat, writeFile } from 'node:fs/promises';
import { dirname } from 'node:path';
import { bacNotice } from './bac-discord.mjs';

const MAX_CASES = 20_000;
const MAX_HISTORY_BEFORE_BAN = 60_000;
const MAX_HISTORY = MAX_HISTORY_BEFORE_BAN + MAX_CASES;
const MAX_STORAGE_BYTES = 192 * 1024 * 1024;
const YEAR = 365 * 86_400_000;
const MAX_TEMPORARY_SECONDS = 10 * YEAR / 1000;
const PERMANENT = Date.UTC(9999, 0, 1);
const DEVICE_TTL = 90 * 86_400_000;
const MAX_DEVICES = 50_000;
const DEVICE_ID = /^[0-9a-f]{64}$/;
const PLAYER_NAME = /^[A-Za-z0-9_]{1,16}$/;
const DISCORD_ID = /^[0-9]{17,22}$/;
const CASE_ID = /^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/;

export class BacError extends Error {
  constructor(status, message) {
    super(message);
    this.status = status;
  }
}

const digest = text => createHash('sha256').update(text).digest();

function legacyCaseId(account, createdAt) {
  const hash = digest(`bac-legacy:${account}:${createdAt}`).toString('hex');
  return [hash.slice(0, 8), hash.slice(8, 12), '8' + hash.slice(13, 16),
    ((parseInt(hash[16], 16) & 3) | 8).toString(16) + hash.slice(17, 20), hash.slice(20, 32)].join('-');
}

function webhookUrl(value) {
  if (!value) return null;
  const url = new URL(value);
  if (url.origin !== 'https://discord.com' || url.username || url.password || url.search || url.hash
      || !/^\/api(?:\/v10)?\/webhooks\/[0-9]{17,22}\/[\w-]{30,}$/.test(url.pathname)) {
    throw new Error('Invalid BAC Discord webhook');
  }
  url.searchParams.set('wait', 'true');
  url.searchParams.set('with_components', 'true');
  return url;
}

export async function createBac({ file, now, rank, uuid, key = '', staff = {}, webhook, privateDiscordLog = false, deviceKey = '', fetcher = fetch }) {
  if (key && (typeof key !== 'string' || key.length < 32 || key.length >= 480)) throw new Error('Invalid BAC bot key');
  const botKey = key ? digest(key) : null;
  const actors = new Map(Object.entries(staff).map(([id, account]) => {
    if (!DISCORD_ID.test(id)) throw new Error('Invalid BAC Discord staff ID');
    return [id, uuid(account)];
  }));
  const destination = webhookUrl(webhook);
  if (deviceKey && (!DEVICE_ID.test(deviceKey) || key === deviceKey)) throw new Error('Invalid BAC device key');
  const cases = new Map();
  const links = new Map();
  const devices = new Map();
  const notices = new Map();
  const blockedDevices = new Map();
  let history = [];
  if (file) {
    try {
      if ((await stat(file)).size > MAX_STORAGE_BYTES) throw new Error('BAC case storage too large');
      const raw = await readFile(file, 'utf8');
      const state = JSON.parse(raw);
      if (![1, 2].includes(state.format) || !Array.isArray(state.cases) || state.cases.length > MAX_CASES
          || (state.format === 2 && (!Array.isArray(state.history) || state.history.length > MAX_HISTORY))
          || (state.links && (!Array.isArray(state.links) || state.links.length > 1000))
          || (state.devices && (!Array.isArray(state.devices) || state.devices.length > MAX_DEVICES))
          || (state.notices && (!Array.isArray(state.notices) || state.notices.length > MAX_HISTORY))) {
        throw new Error('Invalid BAC cases');
      }
      for (const [id, value] of state.cases) {
        const account = uuid(id);
        const caseId = value.caseId ?? legacyCaseId(account, value.createdAt);
        cases.set(account, { ...value, caseId });
        if (state.format !== 1) continue;
        history.push({ action: 'ban', uuid: account, caseId, name: value.name, reason: value.reason,
          actor: value.moderator, at: value.createdAt, expiresAt: value.expiresAt });
        if (value.unbannedAt) history.push({ action: 'unban', uuid: account, caseId, actor: value.unbannedBy, at: value.unbannedAt });
      }
      if (state.format === 2) history = state.history;
      for (const [discordId, account] of state.links ?? []) {
        if (!DISCORD_ID.test(discordId)) throw new Error('Invalid BAC link');
        links.set(discordId, uuid(account));
      }
      for (const [account, known] of state.devices ?? []) {
        if (!Array.isArray(known) || known.length > 4 || known.some(item => !DEVICE_ID.test(item.id))) {
          throw new Error('Invalid BAC device records');
        }
        devices.set(uuid(account), known);
      }
      for (const [id, event] of state.notices ?? []) notices.set(id, event);
    } catch (error) {
      if (error.code !== 'ENOENT') throw error;
    }
  }

  function indexDeviceBans() {
    blockedDevices.clear();
    for (const [account, entry] of activeEntries()) {
      for (const id of entry.devices ?? []) {
        const bans = blockedDevices.get(id) ?? [];
        bans.push({ account, caseId: entry.caseId, expiresAt: entry.expiresAt });
        blockedDevices.set(id, bans);
      }
    }
  }
  indexDeviceBans();

  let tail = Promise.resolve();
  let pendingWrites = 0;
  let notifying = false;
  function write(change) {
    if (pendingWrites >= 32) throw new BacError(503, 'BAC moderation storage is busy');
    pendingWrites++;
    const operation = tail.then(async () => {
      const next = new Map(cases);
      const additions = [];
      const state = { links: new Map(links), devices: new Map(devices), notices: new Map(notices) };
      const result = change(next, additions, state);
      if (additions.length > 0 && history.length + additions.length > MAX_HISTORY || state.notices.size > MAX_HISTORY) {
        throw new BacError(503, 'BAC audit storage limit reached');
      }
      if (file) {
        await mkdir(dirname(file), { recursive: true });
        const encoded = JSON.stringify({ format: 2, cases: [...next], history: history.concat(additions),
          links: [...state.links], devices: [...state.devices], notices: [...state.notices] });
        if (Buffer.byteLength(encoded) > MAX_STORAGE_BYTES) throw new BacError(503, 'BAC case storage too large');
        await writeFile(`${file}.tmp`, encoded, { mode: 0o600 });
        await rename(`${file}.tmp`, file);
      }
      cases.clear();
      for (const [id, value] of next) cases.set(id, value);
      for (const [current, replacement] of [[links, state.links], [devices, state.devices], [notices, state.notices]]) {
        current.clear();
        for (const [id, value] of replacement) current.set(id, value);
      }
      history.push(...additions);
      if (additions.some(entry => ['ban', 'unban'].includes(entry.action))) indexDeviceBans();
      return result;
    }).finally(() => { pendingWrites--; });
    tail = operation.catch(() => {});
    return operation;
  }

  function authenticateBot(authorization) {
    if (!botKey || typeof authorization !== 'string' || authorization.length > 512 || !authorization.startsWith('Bearer ')
        || !timingSafeEqual(digest(authorization.slice(7)), botKey)) throw new BacError(401, 'BAC bot authentication required');
  }

  function staffAccount(authorization, actor) {
    authenticateBot(authorization);
    const account = actors.get(actor) ?? links.get(actor);
    if (!account || !['admin', 'owner'].includes(rank(account).rank)) throw new BacError(403, 'Launcher Admin or Owner required');
    return account;
  }

  function link(authorization, actor, consumeCode) {
    authenticateBot(authorization);
    if (typeof actor !== 'string' || !DISCORD_ID.test(actor)) throw new BacError(422, 'Invalid Discord user');
    return write((_next, _additions, state) => {
      const account = consumeCode();
      if (actors.has(actor) && actors.get(actor) !== account) throw new BacError(409, 'Discord user already linked');
      if ([...actors, ...state.links].some(([id, value]) => value === account && id !== actor)) {
        throw new BacError(409, 'Minecraft account already linked');
      }
      if (state.links.has(actor) && state.links.get(actor) !== account) throw new BacError(409, 'Discord user already linked');
      if (state.links.size >= 1000 && !state.links.has(actor)) throw new BacError(503, 'BAC linking is full');
      state.links.set(actor, account);
      return { linked: true };
    });
  }

  function checkDevice(account, input) {
    if (!deviceKey) throw new BacError(503, 'BAC device checks are unavailable');
    if (typeof input?.device !== 'string' || !DEVICE_ID.test(input.device)
        || input.platform !== 'Windows' || input.architecture !== 'x86_64'
        || !Number.isInteger(input.cores) || input.cores < 1 || input.cores > 1024) {
      throw new BacError(422, 'Invalid BAC device registration');
    }
    const id = createHmac('sha256', deviceKey).update(input.device, 'ascii').digest('hex');
    function status() {
      const at = now();
      const own = cases.get(account);
      if (own && !own.unbannedAt && own.expiresAt > at) return { allowed: false, scope: 'account', expiresAt: own.expiresAt };
      const linked = blockedDevices.get(id)?.find(ban => ban.expiresAt > at);
      if (linked) return { allowed: false, scope: 'device', expiresAt: linked.expiresAt };
      return { allowed: true };
    }
    const current = status();
    const last = devices.get(account)?.find(entry => entry.id === id);
    if (!current.allowed || (last && last.seenAt > now() - 3_600_000)) return current;
    return write((_next, _additions, state) => {
      const verdict = status();
      if (!verdict.allowed) return verdict;
      const at = now();
      if (state.devices.size >= MAX_DEVICES && !state.devices.has(account)) {
        for (const [user, records] of state.devices) {
          if (records.every(entry => entry.seenAt <= at - DEVICE_TTL)) state.devices.delete(user);
        }
        if (state.devices.size >= MAX_DEVICES) throw new BacError(503, 'BAC device storage is full');
      }
      const known = (state.devices.get(account) ?? []).filter(entry => entry.id !== id && entry.seenAt > at - DEVICE_TTL);
      const machine = { platform: input.platform, architecture: input.architecture, cores: input.cores };
      state.devices.set(account, [{ id, seenAt: at, machine }, ...known.slice(0, 3)]);
      return verdict;
    });
  }

  function moderate(authorization, input) {
    staffAccount(authorization, input.actor);
    return write((next, additions, state) => {
      const moderator = staffAccount(authorization, input.actor);
      const id = uuid(input.uuid);
      const existing = next.get(id);
      if (input.action === 'unban') {
        if (!existing || existing.unbannedAt || existing.expiresAt <= now()) throw new BacError(409, 'Account is not banned');
        const at = now();
        next.set(id, { ...existing, unbannedAt: at, unbannedBy: moderator });
        additions.push({ action: 'unban', uuid: id, caseId: existing.caseId, actor: moderator, at });
        if (destination) state.notices.set(`${existing.caseId}:unban`, { action: 'unban', uuid: id,
          name: existing.name, caseId: existing.caseId, at, expiresAt: existing.expiresAt, permanent: existing.permanent,
          devices: existing.devices?.length ?? 0, machine: existing.machine });
        return { uuid: id, active: false, caseId: existing.caseId };
      }
      if (input.action !== 'ban' || typeof input.name !== 'string' || !PLAYER_NAME.test(input.name)
          || typeof input.reason !== 'string' || !input.reason.trim() || input.reason.length > 300
          || /[\x00-\x1f\x7f]/.test(input.reason)) throw new BacError(422, 'Invalid BAC case');
      if (existing && !existing.unbannedAt && existing.expiresAt > now()) throw new BacError(409, 'Account is already banned');
      if (history.length >= MAX_HISTORY_BEFORE_BAN || (next.size >= MAX_CASES && !existing)) {
        throw new BacError(503, 'BAC storage limit reached');
      }
      const createdAt = now();
      const duration = input.durationSeconds === undefined ? YEAR / 1000 : input.durationSeconds;
      if (duration !== null && (!Number.isSafeInteger(duration) || duration < 60 || duration > MAX_TEMPORARY_SECONDS)) {
        throw new BacError(422, 'BAC duration must be from 1 minute to 10 years, or permanent');
      }
      const expiresAt = duration === null ? PERMANENT : createdAt + duration * 1000;
      const caseId = randomUUID();
      const reason = input.reason.trim();
      const known = (state.devices.get(id) ?? []).filter(entry => entry.seenAt > createdAt - DEVICE_TTL);
      const machine = known[0]?.machine;
      next.set(id, { caseId, name: input.name, reason, moderator, createdAt, expiresAt, permanent: duration === null,
        devices: known.map(entry => entry.id), machine, notice: 'disabled' });
      if (destination) state.notices.set(`${caseId}:ban`, { action: 'ban', uuid: id, name: input.name, reason,
        caseId, at: createdAt, expiresAt, permanent: duration === null, devices: known.length, machine });
      additions.push({ action: 'ban', uuid: id, caseId, name: input.name, reason, actor: moderator, at: createdAt,
        expiresAt });
      return { uuid: id, active: true, expiresAt, permanent: duration === null, caseId };
    });
  }

  function review(authorization, input) {
    staffAccount(authorization, input.actor);
    if (input.action === 'history' || input.action === 'info') {
      const account = uuid(input.uuid);
      const entry = cases.get(account);
      if (input.action === 'info') {
        return { uuid: account, active: !!entry && !entry.unbannedAt && entry.expiresAt > now(), caseId: entry?.caseId ?? null };
      }
      return { events: history.filter(event => event.uuid === account).slice(-10).reverse() };
    }
    if (input.action === 'case') {
      return caseDetails(input.caseId);
    }
    throw new BacError(422, 'Invalid BAC query');
  }

  function caseDetails(caseId) {
    if (typeof caseId !== 'string' || !CASE_ID.test(caseId)) throw new BacError(422, 'Invalid BAC case ID');
    const events = history.filter(event => event.caseId === caseId);
    if (!events.length) throw new BacError(404, 'BAC case not found');
    return { events };
  }

  function staffOverview(page) {
    const active = activeEntries();
    const appeals = [...cases.values()].filter(entry => entry.appealedAt && !entry.appealDecision).length;
    const first = Math.max(0, history.length - page * 50);
    const last = Math.max(0, history.length - (page - 1) * 50);
    return { activeBans: active.length, pendingAppeals: appeals, page, total: history.length,
      events: history.slice(first, last).reverse().map(({ caseId, uuid, action, at }) => ({ caseId, uuid, action, at })) };
  }

  function annotate(staffAccount, input) {
    const action = input.action;
    if (!['note', 'appeal-accepted', 'appeal-denied'].includes(action) || typeof input.message !== 'string'
        || !input.message.trim() || input.message.length > 600 || /[\x00-\x1f\x7f]/.test(input.message)) {
      throw new BacError(422, 'Invalid BAC moderation note');
    }
    return write((next, additions) => {
      const actor = staffAccount();
      const { events } = caseDetails(input.caseId);
      const { uuid, caseId } = events[0];
      if (history.length >= MAX_HISTORY_BEFORE_BAN) throw new BacError(503, 'BAC storage limit reached');
      if (events.length >= 100) throw new BacError(409, 'BAC case note limit reached');
      const at = now();
      if (action !== 'note') {
        const current = next.get(uuid);
        if (current?.caseId !== caseId || !current.appealedAt || current.appealDecision) throw new BacError(409, 'No pending appeal');
        next.set(uuid, { ...current, appealDecision: action });
      }
      additions.push({ action, caseId, uuid, actor, at, message: input.message.trim() });
      return { caseId, at };
    });
  }

  function appeal(account, message) {
    if (typeof message !== 'string' || !message.trim() || message.length > 600 || /[\x00-\x1f\x7f]/.test(message)) {
      throw new BacError(422, 'Invalid appeal message');
    }
    return write((next, additions) => {
      const current = next.get(account);
      if (!current || current.unbannedAt || current.expiresAt <= now()) throw new BacError(409, 'No active BAC case');
      if (current.appealedAt) throw new BacError(409, 'An appeal is already on file');
      if (history.length >= MAX_HISTORY_BEFORE_BAN) throw new BacError(503, 'BAC storage limit reached');
      const at = now();
      next.set(account, { ...current, appealedAt: at });
      additions.push({ action: 'appeal', caseId: current.caseId, uuid: account, at, message: message.trim() });
      return { caseId: current.caseId, submittedAt: at };
    });
  }

  function activeEntries() {
    const time = now();
    return [...cases].filter(([, value]) => !value.unbannedAt && value.expiresAt > time);
  }

  function blocklist() {
    return activeEntries().map(([id]) => id).join('\n');
  }

  function publicList() {
    return activeEntries()
      .sort((a, b) => b[1].createdAt - a[1].createdAt)
      .map(([uuid, { name, createdAt, expiresAt }]) => ({ uuid, name, createdAt, expiresAt }));
  }

  async function notify() {
    if (!destination || notifying) return;
    notifying = true;
    try {
      const old = activeEntries().filter(([, entry]) => entry.notice === 'pending').map(([uuid, entry]) => ({
        action: 'ban', uuid, name: entry.name, caseId: entry.caseId, at: entry.createdAt, expiresAt: entry.expiresAt,
      }));
      const queued = [...notices, ...old.map(event => [null, event])];
      for (const [key, event] of queued.slice(0, 5)) {
        const response = await fetcher(destination, {
          method: 'POST', redirect: 'error', signal: AbortSignal.timeout(5000),
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify(bacNotice(event, privateDiscordLog)),
        });
        await response.body?.cancel();
        if (!response.ok) break;
        await write((next, _additions, state) => {
          if (key) state.notices.delete(key);
          else {
            const current = next.get(event.uuid);
            if (current?.caseId === event.caseId) next.set(event.uuid, { ...current, notice: 'sent' });
          }
        });
      }
    } catch {
      // Pending notices survive restarts and retry on the next service tick.
    } finally { notifying = false; }
  }

  return { moderate, review, link, checkDevice, appeal, caseDetails, staffOverview, annotate, blocklist, publicList, notify, flush: () => tail };
}
