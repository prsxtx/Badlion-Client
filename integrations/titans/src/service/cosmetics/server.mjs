import http from 'node:http';
import { createBac, BacError } from './bac.mjs';
import { createBacStaffSessions } from './bac-staff.mjs';
import { createClientSystems, ClientSystemsError } from './client-systems.mjs';
import { createStaffCosmetics, StaffCosmeticsError, staffCosmeticId, publicStaffSelection } from './staff-cosmetics.mjs';
import { createCosmeticActivity } from './cosmetic-activity.mjs';
import { createLauncherSocial, ChatError } from './launcher-social.mjs';
import { randomBytes, createHash, timingSafeEqual } from 'node:crypto';
import { canAccessBeta, createRanks, RANKS, RankError } from './ranks.mjs';
import { createFriends, FriendError } from './friends.mjs';
import { createSprays, SprayError } from './sprays.mjs';
import { cleanConfig, createConfigs, ConfigError } from './configs.mjs';
import { createCommunity, CommunityError } from './community.mjs';
import { cleanHologram,canHologram,HologramError } from './holograms.mjs';
import { createPremium,cleanPremium,PremiumError } from './premium.mjs';
import { createPrivateSync, PrivateSyncError } from './private-sync.mjs';
import {released,seasonalStatus,lockedSelection,publicSeasonal} from './seasonal.mjs';
import { readFile, mkdir, open, writeFile, rename } from 'node:fs/promises';
import { pipeline } from 'node:stream/promises';
import { dirname, resolve } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { isIP } from 'node:net';

const ROOT = dirname(fileURLToPath(import.meta.url));
const catalog = JSON.parse(await readFile(resolve(ROOT, 'catalog.json'), 'utf8'));
const configSchema = JSON.parse(await readFile(resolve(ROOT, 'config-schema.json'), 'utf8'));
const configTemplates = JSON.parse(await readFile(resolve(ROOT, 'config-templates.json'), 'utf8'));
const staffAssets = new Map(await Promise.all([
  ['/', 'bac-staff.html', 'text/html; charset=utf-8'],
  ['/dashboard.js', 'bac-staff.js', 'text/javascript; charset=utf-8'],
  ['/dashboard.css', 'bac-staff.css', 'text/css; charset=utf-8'],
].map(async ([route, name, type]) => ['/v1/bac/staff' + route, { type, body: await readFile(resolve(ROOT, name)) }])));
const capeIds = new Set(catalog.capes);
const shieldIds = new Set(catalog.shields);
const wingIds = new Set(catalog.wings);
const sizedCosmetics = new Map([
  ['cape', capeIds], ['shield', shieldIds], ['wings', wingIds],
  ['hat', new Set(catalog.hats)], ['companion', new Set(catalog.companions)],
  ['sword', new Set(catalog.swords)], ['bow', new Set(catalog.bows)],
]);
const LIMIT = 16_384;
const MAX_PROFILES = 20_000;
const MAX_SESSIONS = 10_000;
const CHALLENGE_TTL = 60_000;
const TOKEN_TTL = 6 * 60 * 60 * 1000;
const PROFILE_TTL = 30 * 24 * 60 * 60 * 1000;

class HttpError extends Error {
  constructor(status, message) { super(message); this.status = status; }
}
export function uuid(value) {
  if (typeof value !== 'string') throw new HttpError(400, 'Invalid UUID');
  const compact = value.replaceAll('-', '').toLowerCase();
  if (!/^[a-f0-9]{32}$/.test(compact) || !(/^[a-f0-9]{32}$/i.test(value) || /^[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(value))) throw new HttpError(400, 'Invalid UUID');
  return compact.replace(/^(.{8})(.{4})(.{4})(.{4})(.{12})$/, '$1-$2-$3-$4-$5');
}
function cosmeticStyle(input) {
  if (!input || typeof input !== 'object' || Array.isArray(input)) throw new HttpError(422,'Invalid cosmetic style');
  const {petSize=100,petOffset=0,petHeight=0,petAnimations=true,capeColor=0xFFFFFF,shieldColor=0xFFFFFF,petColor=0xFFFFFF}=input;
  for(const [value,min,max] of [[petSize,50,150],[petOffset,0,30],[petHeight,-20,20],[capeColor,0,0xFFFFFF],[shieldColor,0,0xFFFFFF],[petColor,0,0xFFFFFF]])
    if(!Number.isInteger(value)||value<min||value>max)throw new HttpError(422,'Invalid cosmetic style value');
  if(typeof petAnimations!=='boolean')throw new HttpError(422,'Invalid pet animation preference');
  return {petSize,petOffset,petHeight,petAnimations,capeColor,shieldColor,petColor};
}
function wardrobe(input) {
  if (!input || typeof input !== 'object' || Array.isArray(input)) throw new HttpError(422, 'Invalid wardrobe');
  const {hat=null,companion=null,sword=null,bow=null,hatColor=0xFFFFFF,wingsColor=0xFFFFFF,itemColor=0xFFFFFF,leftShoulder=true,emote=null,emoteNonce=0,emoteAge=0}=input;
  for(const [id,list] of [[hat,catalog.hats],[companion,catalog.companions],[sword,catalog.swords],[bow,catalog.bows],[emote,catalog.emotes]])
    if(id!==null&&!list.includes(id))throw new HttpError(422,'Unknown wardrobe design');
  for(const color of [hatColor,wingsColor,itemColor])if(!Number.isInteger(color)||color<0||color>0xFFFFFF)throw new HttpError(422,'Invalid cosmetic color');
  if(typeof leftShoulder!=='boolean'||!Number.isSafeInteger(emoteNonce)||emoteNonce<0||!Number.isInteger(emoteAge)||emoteAge<0||emoteAge>6000)throw new HttpError(422,'Invalid wardrobe settings');
  return {hat,companion,sword,bow,hatColor,wingsColor,itemColor,leftShoulder,emote,emoteNonce,emoteAge,...(Object.hasOwn(input,'style')?{style:cosmeticStyle(input.style)}:{})};
}
function profile(input) {
  if (!input || typeof input !== 'object' || Array.isArray(input)) throw new HttpError(400, 'Invalid profile');
  const { cape = null, shield = null, shieldSize = 100 } = input;
  const message={...(Object.hasOwn(input,'hologram')?{hologram:cleanHologram(input.hologram)}:{}),...(Object.hasOwn(input,'premium')?{premium:input.premium===null?null:cleanPremium(input.premium,catalog.companions)}:{})};
  if (Object.hasOwn(input, 'hatPositions')) {
    const positions = input.hatPositions;
    if (!positions || typeof positions !== 'object' || Array.isArray(positions)) {
      throw new HttpError(422, 'Invalid hat positions');
    }
    message.hatPositions = Object.create(null);
    for (const [id, offset] of Object.entries(positions)) {
      if (!catalog.hats.includes(id) || !offset || typeof offset !== 'object' || Array.isArray(offset)) {
        throw new HttpError(422, 'Unknown hat position');
      }
      const position = {};
      for (const axis of ['x', 'y', 'z']) {
        const pixels = offset[axis] ?? 0;
        if (!Number.isInteger(pixels) || pixels < -16 || pixels > 16) {
          throw new HttpError(422, 'Hat position outside permitted range');
        }
        position[axis] = pixels;
      }
      message.hatPositions[id] = position;
    }
  }
  if (Object.hasOwn(input, 'sizes')) {
    if (!input.sizes || typeof input.sizes !== 'object' || Array.isArray(input.sizes)) throw new HttpError(422, 'Invalid cosmetic sizes');
    message.sizes = Object.create(null);
    for (const [key, percent] of Object.entries(input.sizes)) {
      const separator = key.indexOf(':');
      const kind = key.slice(0, separator);
      const id = key.slice(separator + 1);
      if (separator < 1 || !(sizedCosmetics.get(kind)?.has(id) || ['cape','shield'].includes(kind) && staffCosmeticId(id)) || !Number.isInteger(percent) || percent < (kind === 'companion' ? 50 : 75) || percent > 150) {
        throw new HttpError(422, 'Invalid cosmetic size');
      }
      message.sizes[key] = percent;
    }
  }
  if (cape !== null && !capeIds.has(cape) && !staffCosmeticId(cape)) throw new HttpError(422, 'Unknown cape');
  if (shield !== null && !shieldIds.has(shield) && !staffCosmeticId(shield)) throw new HttpError(422, 'Unknown shield');
  if (!Number.isInteger(shieldSize) || shieldSize < 75 || shieldSize > 150) throw new HttpError(422, 'Invalid shield size');
  if (Object.hasOwn(input, 'wings')) {
    const { wings = null, wingsSize = 100, wingsSpeed = 100 } = input;
    if (wings !== null && !wingIds.has(wings)) throw new HttpError(422, 'Unknown wings');
    if (!Number.isInteger(wingsSize) || wingsSize < 75 || wingsSize > 150 || !Number.isInteger(wingsSpeed) || wingsSpeed < 25 || wingsSpeed > 200) throw new HttpError(422, 'Invalid wings settings');
    return { cape, shield, shieldSize, wings, wingsSize, wingsSpeed, ...message, ...(Object.hasOwn(input,'wardrobe')?{wardrobe:wardrobe(input.wardrobe)}:{}) };
  }
  return { cape, shield, shieldSize, ...message, ...(Object.hasOwn(input,'wardrobe')?{wardrobe:wardrobe(input.wardrobe)}:{}) };
}
function send(response, status, body) {
  response.writeHead(status, { 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': 'no-store', 'X-Content-Type-Options': 'nosniff' });
  response.end(JSON.stringify(body));
}
function json(request, limit = LIMIT) {
  if (!(request.headers['content-type'] ?? '').toLowerCase().startsWith('application/json')) throw new HttpError(415, 'JSON required');
  if (Number(request.headers['content-length'] ?? 0) > limit) { request.resume(); throw new HttpError(413, 'Request too large'); }
  return new Promise((accept, reject) => {
    let size = 0, rejected = false; const chunks = [];
    request.on('data', chunk => {
      size += chunk.length;
      if (size > limit) { rejected = true; chunks.length = 0; reject(new HttpError(413, 'Request too large')); }
      else if (!rejected) chunks.push(chunk);
    });
    request.on('error', reject);
    request.on('end', () => {
      if (rejected) return;
      try {
        const value = JSON.parse(Buffer.concat(chunks).toString('utf8'));
        if (!value || typeof value !== 'object' || Array.isArray(value)) throw new Error();
        accept(value);
      } catch { reject(new HttpError(400, 'Invalid JSON')); }
    });
  });
}
const tokenHash = value => createHash('sha256').update(value).digest('hex');

/** The Minecraft access token never reaches this service. Mojang confirms the random join challenge. */
async function verifyMojang(name, serverId) {
  const url = new URL('https://sessionserver.mojang.com/session/minecraft/hasJoined');
  url.searchParams.set('username', name); url.searchParams.set('serverId', serverId);
  const response = await fetch(url, { signal: AbortSignal.timeout(8000), redirect: 'error' });
  if (response.status === 204 || response.status === 403) return null;
  if (!response.ok) throw new HttpError(503, 'Minecraft authentication unavailable');
  const reader = response.body.getReader(); let size = 0; const chunks = [];
  try {
    for (;;) {
      const { done, value } = await reader.read(); if (done) break;
      size += value.length; if (size > 65_536) throw new HttpError(503, 'Invalid authentication response');
      chunks.push(Buffer.from(value));
    }
  } finally { await reader.cancel().catch(() => {}); }
  try { return JSON.parse(Buffer.concat(chunks).toString('utf8')); }
  catch { throw new HttpError(503, 'Invalid authentication response'); }
}

/** Verifier injection is for automated tests; the executable always uses verifyMojang. */
export async function createService({ file = resolve(process.env.DATA_DIR ?? resolve(ROOT, 'data'), 'profiles.json'), rankFile = file ? resolve(dirname(file), 'ranks.json') : null, friendFile = file ? resolve(dirname(file), 'friends.json') : null, configFile = file ? resolve(dirname(file), 'configs.json') : null, staffDirectory = process.env.STAFF_COSMETICS_DIR, betaDirectory = process.env.BETA_CLIENT_DIR, adminKey = '', bacOptions = {}, verifySession = verifyMojang, now = Date.now, seasonalNow = now, rateLimit = 300, trustProxy = false } = {}) {
  const launcherSocial = await createLauncherSocial({ file: file ? resolve(dirname(file), 'launcher-social.json') : null, now, verifySession, readJson: json, send });
  const social = await createFriends({ file: friendFile, now });
  const sprayStore = createSprays({ ids: catalog.sprays, now });
  const privateSync = createPrivateSync(file ? resolve(dirname(file), 'private-sync') : null, now);
  const configStore = await createConfigs({ file: configFile, schema: configSchema, templates: configTemplates, now, quota:id=>premium.allowed(id)?200:50 });
  const community=await createCommunity({file:file?resolve(dirname(file),'community.json'):null,now,readConfig:(code,owner)=>({...configStore.read(code,owner),authorId:configStore.identity(code,owner)}),friends:id=>social.list(id).friends});
  if (adminKey && (typeof adminKey !== 'string' || adminKey.length < 32)) throw new Error('Rank admin key must have at least 32 characters');
  if (bacOptions.key && bacOptions.key === adminKey) throw new Error('BAC needs a separate bot key');
  const rankStore = await createRanks({ file: rankFile, now });
  const bac = await createBac({ ...bacOptions, file: file ? resolve(dirname(file), 'bac-cases.json') : null, now, uuid, rank: id => rankStore.get(id) });
  const bacStaff = createBacStaffSessions({ now, rank: id => rankStore.get(id) });
  const clientSystems = await createClientSystems({ file: file ? resolve(dirname(file), 'client-systems.json') : null, now, rank: id => rankStore.get(id) });
  await clientSystems.recordCatalog(createHash('sha256').update(JSON.stringify(catalog)).digest('hex'),
    Object.fromEntries(Object.entries(catalog).filter(([, values]) => Array.isArray(values)).map(([kind, values]) => [kind, values.length])));
  const premium=await createPremium({file:file?resolve(dirname(file),'premium.json'):null,now,rank:id=>rankStore.get(id),friends:id=>social.list(id).friends,companions:catalog.companions,emotes:catalog.emotes,
    readProfile:id=>publicProfile(id,profiles.get(id)),
    validateOutfit:profile,validateBackup:input=>{
      if(!input||typeof input!=='object'||Array.isArray(input)||!Array.isArray(input.outfits)||input.outfits.length>256)throw new PremiumError(422,'Invalid backup');
      const config=cleanConfig(input.config,configSchema);
      const outfits=input.outfits.map(o=>{if(!o||typeof o.name!=='string'||o.name.length>32||/[\x00-\x1f]/.test(o.name))throw new PremiumError(422,'Invalid outfit name');return {name:o.name,profile:profile(o.profile)};});
      const templates=input.templates??[];if(!Array.isArray(templates)||templates.length>20)throw new PremiumError(422,'Template limit');
      return {config,outfits,templates:templates.map(cleanHologram),appearance:input.appearance?cleanPremium(input.appearance,catalog.companions):null};
    }});

  const profiles = new Map(), challenges = new Map(), tokens = new Map(), rates = new Map();
  const staffCosmetics = await createStaffCosmetics({ directory: staffDirectory, rank: id => rankStore.get(id), readProfile: id => profiles.get(id), now });
  let persist = Promise.resolve();
  let mutations = Promise.resolve();
  const mutate = action => { const operation = mutations.then(action); mutations = operation.catch(() => {}); return operation; };
  if (file) {
    try {
      const raw = await readFile(file, 'utf8');
      if (raw.length > 8_000_000) throw new Error('Profile database too large');
      const stored = JSON.parse(raw);
      if (stored.format !== 1 || !Array.isArray(stored.profiles) || stored.profiles.length > MAX_PROFILES) throw new Error('Invalid profile database');
      for (const entry of stored.profiles) {
        const id = uuid(entry.uuid), selection = profile(entry);
        if (!Number.isFinite(entry.updatedAt)) throw new Error('Invalid profile timestamp');
        if (now() - entry.updatedAt <= PROFILE_TTL) profiles.set(id, { ...selection, updatedAt: entry.updatedAt });
      }
    } catch (error) { if (error.code !== 'ENOENT') throw error; }
  }
  const save = () => {
    if (!file) return Promise.resolve();
    const body = JSON.stringify({ format: 1, profiles: [...profiles].map(([id, value]) => ({ uuid: id, ...value })) });
    const operation = persist.then(async () => {
      await mkdir(dirname(file), { recursive: true });
      await writeFile(`${file}.tmp`, body, { mode: 0o600 });
      await rename(`${file}.tmp`, file);
    });
    persist = operation.catch(() => {});
    return operation;
  };
  function publicProfile(id,value){
    if(!value||now()-value.updatedAt>120000)return null;
    const { updatedAt, ...storedSelection } = value;
    const selection=publicStaffSelection(publicSeasonal(storedSelection,seasonalNow()));
    const current=selection.wardrobe ? {...selection,wardrobe:{...selection.wardrobe,emoteAge:selection.wardrobe.emote?Math.min(6000,selection.wardrobe.emoteAge+Math.max(0,now()-updatedAt)):0}} : selection;
    const rank=rankStore.get(id);
    const appearance = premium.appearance(id, current.premium
      ? { ...current.premium, trickAge: Math.min(6000, current.premium.trickAge + Math.max(0, now() - updatedAt)) }
      : null);
    const cosmeticEffects = Boolean(appearance || current.hologram);
    return { ...current,
      ...(Object.hasOwn(current, 'premium') || Object.hasOwn(current, 'hologram')
        ? { premium: appearance, premiumEligible: cosmeticEffects, premiumValidForMillis: cosmeticEffects ? 30_000 : 0 }
        : {}),
      ...rank };
  }
  const cosmeticActivity = createCosmeticActivity({ now, readProfile: id => publicProfile(id, profiles.get(id)) });
  function cleanup() {
    cosmeticActivity.prune();
    sprayStore.cleanup();
    const time = now();
    for (const [key, value] of challenges) if (value.expiresAt <= time) challenges.delete(key);
    for (const [key, value] of tokens) if (value.expiresAt <= time) tokens.delete(key);
    for (const [key, value] of rates) if (time - value.start >= 60_000) rates.delete(key);
    for (const [key, value] of profiles) if (time - value.updatedAt > PROFILE_TTL) profiles.delete(key);
  }
  function authorized(request) {
    const header = request.headers.authorization ?? '';
    if (!/^Bearer [A-Za-z0-9_-]{43}$/.test(header)) throw new HttpError(401, 'Authentication required');
    const session = tokens.get(tokenHash(header.slice(7)));
    if (!session || session.expiresAt <= now()) throw new HttpError(401, 'Session expired');
    return session.uuid;
  }
  function administrator(request){
    const header=request.headers.authorization,candidate=typeof header==='string'&&header.startsWith('Bearer ')&&header.length<512?header.slice(7):'';
    if(!adminKey||!candidate||!timingSafeEqual(createHash('sha256').update(candidate).digest(),createHash('sha256').update(adminKey).digest()))throw new HttpError(401,'Administrator authentication required');
  }
  const server = http.createServer({ maxHeaderSize: 8192 }, async (request, response) => {
    try {
      cleanup();
      response.setHeader('Cache-Control', 'no-store');
      // Only enable this behind the supplied, exclusively reachable proxy, which overwrites XFF.
      const forwarded = request.headers['x-forwarded-for'];
      const peer = trustProxy && typeof forwarded === 'string' && isIP(forwarded) ? forwarded : request.socket.remoteAddress ?? 'unknown';
      let rate = rates.get(peer);
      if (!rate) {
        if (rates.size >= MAX_SESSIONS) throw new HttpError(503, 'Service busy');
        rates.set(peer, rate = { start: now(), count: 0, challenges: 0 });
      }
      if (++rate.count > rateLimit) { response.setHeader('Retry-After', '60'); throw new HttpError(429, 'Too many requests'); }
      if (request.method === 'POST' && request.url === '/v1/bac/staff-code') {
        return send(response, 201, bacStaff.issue(authorized(request)));
      }
      if (request.method === 'POST' && request.url === '/v1/bac/device-check') {
        const account = authorized(request);
        const input = await json(request, 1024);
        return send(response, 200, await bac.checkDevice(account, input));
      }
      if (request.url.startsWith('/v1/bac/staff/')) {
        const asset = staffAssets.get(request.url);
        if (request.method === 'GET' && asset) {
          response.writeHead(200, {
            'Content-Type': asset.type,
            'Content-Security-Policy': "default-src 'none'; script-src 'self'; style-src 'self'; connect-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'",
            'Referrer-Policy': 'no-referrer',
            'X-Content-Type-Options': 'nosniff',
          });
          return response.end(asset.body);
        }
        const method = request.method;
        const route = request.url.slice('/v1/bac/staff/'.length);
        if (method === 'POST' && request.headers['x-bac-staff'] !== '1') throw new HttpError(403, 'BAC dashboard request required');
        if (method === 'POST' && route === 'session') {
          const input = await json(request, 1024);
          const session = bacStaff.exchange(input.code);
          response.setHeader('Set-Cookie', bacStaff.cookie(session));
          return send(response, 201, { signedIn: true });
        }
        if (method === 'POST' && route === 'sign-out') {
          response.setHeader('Set-Cookie', bacStaff.end(request.headers.cookie));
          return send(response, 200, { signedIn: false });
        }
        const staffAccount = () => bacStaff.authenticate(request.headers.cookie);
        staffAccount();
        if (method === 'GET' && /^overview(?:\?page=[0-9]{1,4})?$/.test(route)) {
          const page = Number(route.split('=')[1] ?? 1);
          if (page < 1) throw new HttpError(400, 'Invalid page');
          return send(response, 200, bac.staffOverview(page));
        }
        if (method === 'GET' && route.startsWith('case/')) {
          return send(response, 200, bac.caseDetails(route.slice('case/'.length)));
        }
        if (method === 'POST' && route === 'annotation') {
          return send(response, 201, await bac.annotate(staffAccount, await json(request, 4096)));
        }
        throw new HttpError(404, 'Unknown BAC dashboard route');
      }
      if (request.method === 'GET' && request.url === '/v1/bac/blocklist') {
        response.writeHead(200, { 'Content-Type': 'text/plain; charset=utf-8', 'X-Content-Type-Options': 'nosniff' });
        return response.end(bac.blocklist());
      }
      if (request.method === 'GET' && /^\/v1\/bac\/bans(?:\?page=[0-9]{1,3})?$/.test(request.url)) {
        const page = Number(request.url.split('=')[1] ?? 1);
        if (page < 1) throw new HttpError(400, 'Invalid page');
        const active = bac.publicList(), offset = (page - 1) * 100;
        return send(response, 200, { bans: active.slice(offset, offset + 100), page, total: active.length });
      }
      if (request.method === 'POST' && request.url === '/v1/admin/bac') {
        const input = await json(request);
        if (!input || typeof input !== 'object' || Array.isArray(input)) throw new HttpError(400, 'Invalid BAC case');
        if (input.action === 'link') {
          return send(response, 200, await bac.link(request.headers.authorization, input.actor, () => bacStaff.consume(input.code)));
        }
        if (['info', 'case', 'history'].includes(input.action)) {
          return send(response, 200, bac.review(request.headers.authorization, input));
        }
        const result = await bac.moderate(request.headers.authorization, input);
        void bac.notify();
        return send(response, 200, result);
      }
      if (request.method === 'POST' && request.url === '/v1/bac/appeals') {
        const account = authorized(request);
        const input = await json(request, 4096);
        return send(response, 201, await bac.appeal(account, input.message));
      }
      if (request.url === '/health' && request.method === 'GET') return send(response, 200, { service: 'titans-cosmetics', version: 20, capabilities: ['sprays', 'wings', 'wardrobe', 'emotes', 'configs', 'sets', 'petStyle', 'community', 'parties', 'holograms', 'premium', 'inlineHolograms', 'atelierCollection', 'seasonalCosmetics', 'accountState', 'freeCosmetics', 'cosmeticSizes', 'privateSync', 'hatPositions', 'launcherChat', 'cosmeticActivity', 'staffCosmetics', 'clientPolicy', 'supportIssues', 'controlAudit', 'bac'] });
      if (await launcherSocial.route(request, response)) return;
      if (request.url === '/v1/client-policy' && request.method === 'GET') return send(response, 200, clientSystems.policy(authorized(request)));
      if (request.url === '/v1/issues') {
        const owner = authorized(request);
        if (request.method === 'GET') return send(response, 200, { issues: clientSystems.issues(owner).slice(-50).reverse().map(({ steps, owner, ...summary }) => summary) });
        if (request.method === 'POST') return send(response, 201, await clientSystems.submitIssue(owner, await json(request)));
      }
      if (request.url === '/v1/admin/client-systems') {
        administrator(request);
        if (request.method === 'GET') return send(response, 200, { ...clientSystems.inspect(), rankAudit: rankStore.history() });
        if (request.method === 'PUT') return send(response, 200, await clientSystems.configure(await json(request)));
      }
      if (request.url === '/v1/admin/issues') {
        administrator(request);
        if (request.method === 'GET') return send(response, 200, { issues: clientSystems.issues() });
        if (request.method === 'PUT') return send(response, 200, await clientSystems.updateIssue(await json(request)));
      }
      const beta = /^\/v1\/beta-client\/(catalog|([a-f0-9]{64})\.jar)$/.exec(request.url);
      if (beta && request.method === 'GET') {
        const owner = authorized(request);
        if (!canAccessBeta(rankStore.get(owner).rank)) throw new HttpError(403, 'Beta client access required');
        if (!betaDirectory) throw new HttpError(404, 'No beta client published');
        const digest = beta[2];
        let asset;
        try {
          asset = await open(digest ? resolve(betaDirectory, 'files', digest + '.jar') : resolve(betaDirectory, 'beta.json'), 'r');
        } catch (error) {
          if (error.code === 'ENOENT') throw new HttpError(404, 'No beta client published');
          throw error;
        }
        try {
          const stat = await asset.stat();
          const { size } = stat;
          if (!stat.isFile() || size <= 0 || size > (digest ? 1024 : 1) * 1024 * 1024) throw new HttpError(500, 'Invalid beta artifact');
          response.writeHead(200, {
            'Content-Length': size,
            'Content-Type': digest ? 'application/java-archive' : 'application/json',
          });
          await pipeline(asset.createReadStream(), response);
        } finally {
          await asset.close();
        }
        return;
      }
      if (request.url === '/v1/staff-cosmetics' && request.method === 'POST') {
        const owner = authorized(request);
        return send(response, 200, staffCosmetics.exchange(owner, await json(request)));
      }
      if (request.url === '/v1/private-sync' || request.url.startsWith('/v1/private-sync/')) {
        return await privateSync(request, response, authorized(request), send);
      }
      if (request.url === '/v1/account' && request.method === 'GET') {
        const owner = authorized(request), session = tokens.get(tokenHash(request.headers.authorization.slice(7)));
        return send(response, 200, { uuid: owner, name: session.name, now: now(),
          ...rankStore.get(owner), premium: premium.entitlements(owner), policy: clientSystems.policy(owner), validForSeconds: 30 });
      }
      if(request.url==='/v1/premium'&&request.method==='POST'){
        const owner=authorized(request),session=tokens.get(tokenHash(request.headers.authorization.slice(7))),body=await json(request,256_000);
        if(body.action==='preview'){
          const id=uuid(body.uuid),value=profiles.get(id);if(!social.list(owner).friends.some(f=>f.uuid===id)&&owner!==id)throw new PremiumError(403,'Choose a mutual friend');
          return send(response,200,{profile:publicProfile(id,value)});
        }
        return send(response,200,await premium.exchange(owner,session.name,body));
      }
      if(request.url==='/v1/admin/premium'&&request.method==='POST'){administrator(request);return send(response,200,await premium.admin(await json(request)));}
      if(request.url==='/v1/community'&&request.method==='POST'){
        const owner=authorized(request),session=tokens.get(tokenHash(request.headers.authorization.slice(7)));
        return send(response,200,await community.exchange(owner,session.name,await json(request)));
      }
      if(request.url==='/v1/admin/community'&&request.method==='POST'){administrator(request);const body=await json(request);return send(response,200,body.action==='rankExpiries'?{entries:rankStore.expiring()}:await community.admin(body));}
      if (request.url.startsWith('/v1/configs')) {
        if (request.url === '/v1/configs/list' && request.method === 'POST') {
          const body = await json(request);
          return send(response, 200, configStore.list(body, body.view === 'mine' ? authorized(request) : null));
        }
        const owner = request.headers.authorization ? authorized(request) : null;
        const session = owner ? tokens.get(tokenHash(request.headers.authorization.slice(7))) : null;
        if (request.url === '/v1/configs' && request.method === 'POST') {
          if (!owner) throw new HttpError(401, 'Authentication required');
          return send(response, 200, await configStore.create(await json(request, 256_000), owner, session.name));
        }
        const match = /^\/v1\/configs\/(TITANS-[A-Z0-9]{8})(?:\/(history|download|revisions\/([1-9][0-9]{0,6})))?$/.exec(request.url);
        if (!match) throw new HttpError(404, 'Not found');
        const code = match[1], route = match[2];
        if (request.method === 'GET' && !route) return send(response, 200, configStore.read(code, owner));
        if (!owner) throw new HttpError(401, 'Authentication required');
        if (!route && request.method === 'PUT') return send(response, 200, await configStore.update(code, await json(request, 256_000), owner, session.name));
        if (!route && request.method === 'DELETE') return send(response, 200, await configStore.remove(code, await json(request), owner));
        if (route === 'download' && request.method === 'POST') return send(response, 200, await configStore.download(code, owner));
        if (route === 'history' && request.method === 'GET') return send(response, 200, configStore.history(code, owner));
        if (match[3] && request.method === 'GET') return send(response, 200, configStore.revision(code, Number(match[3]), owner));
        throw new HttpError(404, 'Not found');
      }
      if (request.url === '/v1/sprays' && request.method === 'POST') {
        const id = authorized(request);
        const body=await json(request);if(body.place&&!released(body.place.design,seasonalNow()))throw new HttpError(403,'Available 31 December 2026 at 00:00 Europe/Berlin');
        const result=sprayStore.exchange(id, body);result.sprays=result.sprays.filter(s=>released(s.design,seasonalNow()));return send(response, 200, result);
      }
      if (request.url.startsWith('/v1/friends')) {
        const id = authorized(request);
        if (request.url === '/v1/friends' && request.method === 'GET') return send(response, 200, social.list(id));
        if (request.url === '/v1/friends/presence' && request.method === 'DELETE') { social.offline(id); return send(response, 200, { ok: true }); }
        const body = await json(request);
        if (request.url === '/v1/friends/request' && request.method === 'POST') await social.request(id, body.name);
        else if (request.url === '/v1/friends/respond' && request.method === 'POST') await social.respond(id, body.uuid, body.accept);
        else if (request.url === '/v1/friends/link' && request.method === 'DELETE') await social.remove(id, body.uuid);
        else if (request.url === '/v1/friends/block' && request.method === 'POST') await social.remove(id, body.uuid, true);
        else if (request.url === '/v1/friends/presence' && request.method === 'PUT') await social.presence(id, body.visible);
        else throw new HttpError(404, 'Not found');
        return send(response, 200, { ok: true });
      }
      if (request.url === '/v1/catalog' && request.method === 'GET') return send(response, 200, {...catalog,seasonal:seasonalStatus(seasonalNow())});
      if (request.url === '/v1/rank-catalog' && request.method === 'GET') return send(response, 200, { ranks: RANKS });
      if (request.url === '/v1/admin/rank' && request.method === 'PUT') {
        const header = request.headers.authorization;
        const candidate = typeof header === 'string' && header.startsWith('Bearer ') && header.length < 512 ? header.slice(7) : '';
        if (!adminKey || !candidate || !timingSafeEqual(createHash('sha256').update(candidate).digest(), createHash('sha256').update(adminKey).digest())) throw new HttpError(401, 'Rank administrator authentication required');
        const body = await json(request);
        const result = await rankStore.assign({ ...body, uuid: uuid(body.uuid) });
        return send(response, 200, result);
      }
      if (request.url === '/v1/auth/challenge' && request.method === 'POST') {
        if (++rate.challenges > 30 || challenges.size >= MAX_SESSIONS) throw new HttpError(429, 'Too many authentication attempts');
        const body = await json(request), id = uuid(body.uuid);
        if (typeof body.name !== 'string' || !/^[A-Za-z0-9_]{1,16}$/.test(body.name)) throw new HttpError(400, 'Invalid Minecraft name');
        const challengeId = randomBytes(24).toString('base64url'), serverId = createHash('sha1').update(`adin-cosmetics:v1:${challengeId}`).digest('hex'), expiresAt = now() + CHALLENGE_TTL;
        challenges.set(challengeId, { uuid: id, name: body.name, serverId, expiresAt });
        return send(response, 200, { challengeId, serverId, expiresAt });
      }
      if (request.url === '/v1/auth/verify' && request.method === 'POST') {
        const body = await json(request), challenge = challenges.get(body.challengeId);
        if (!challenge || challenge.expiresAt <= now()) throw new HttpError(401, 'Challenge expired');
        // Consume before awaiting upstream verification, including on failure and concurrent replay.
        challenges.delete(body.challengeId);
        const result = await verifySession(challenge.name, challenge.serverId);
        if (challenge.expiresAt <= now() || !result || uuid(result.id) !== challenge.uuid || typeof result.name !== 'string' || result.name.toLowerCase() !== challenge.name.toLowerCase()) throw new HttpError(401, 'Minecraft identity not verified');
        if (tokens.size >= MAX_SESSIONS) throw new HttpError(503, 'Service busy');
        const token = randomBytes(32).toString('base64url'), expiresAt = now() + TOKEN_TTL;
        await social.identify(challenge.uuid, result.name);
        tokens.set(tokenHash(token), { uuid: challenge.uuid, name: result.name, expiresAt });
        return send(response, 200, { token, expiresAt });
      }
      if (request.url === '/v1/profile' && request.method === 'PUT') {
        const id = authorized(request), value = profile(await json(request));
        await mutate(async () => {
          staffCosmetics.validate(id, value);
          if (!profiles.has(id) && profiles.size >= MAX_PROFILES) throw new HttpError(503, 'Profile capacity reached');
          if(lockedSelection(value,seasonalNow()))throw new HttpError(403,'Available 31 December 2026 at 00:00 Europe/Berlin');
          const previous = profiles.get(id);
          if(!Object.hasOwn(value,'hologram')&&previous?.hologram)value.hologram=previous.hologram;
          if(!Object.hasOwn(value,'premium')&&previous?.premium)value.premium=previous.premium;
          profiles.set(id, { ...value, updatedAt: now() });
          try { await save(); } catch (error) { if (previous) profiles.set(id, previous); else profiles.delete(id); throw error; }
        });
        cosmeticActivity.publish(id);
        return send(response, 200, { ok: true });
      }
      if (request.url === '/v1/profile' && request.method === 'DELETE') {
        const id = authorized(request);
        await mutate(async () => {
          const previous = profiles.get(id); profiles.delete(id);
          try { await save(); } catch (error) { if (previous) profiles.set(id, previous); throw error; }
        });
        cosmeticActivity.publish(id);
        return send(response, 200, { ok: true });
      }
      if (request.url === '/v1/cosmetic-activity' && request.method === 'POST') {
        const body = await json(request, 64 * 1024);
        if (!Array.isArray(body.uuids) || !body.uuids.length || body.uuids.length > 1024
            || body.cursor !== null && (typeof body.cursor !== 'string' || !/^[a-f0-9]{32}\/\d{1,16}$/.test(body.cursor))) {
          throw new HttpError(400, 'Invalid cosmetic activity subscription');
        }
        const controller = new AbortController();
        const closed = () => controller.abort();
        response.once('close', closed);
        try {
          const result = await cosmeticActivity.wait(new Set(body.uuids.map(uuid)), body.cursor, controller.signal);
          if (!response.destroyed) send(response, 200, result);
        } finally { response.removeListener('close', closed); }
        return;
      }
      if (request.url === '/v1/profiles' && request.method === 'POST') {
        const body = await json(request);
        if (!Array.isArray(body.uuids) || body.uuids.length > 128) throw new HttpError(400, 'At most 128 UUIDs required');
        const found = {};
        for (const id of new Set(body.uuids.map(uuid))) {
          const value = profiles.get(id);
          if (value && now() - value.updatedAt <= 120_000) {
            found[id] = publicProfile(id,value);
          }
        }
        return send(response, 200, { profiles: found, ttlSeconds: 120,seasonal:seasonalStatus(seasonalNow()) });
      }
      throw new HttpError(404, 'Not found');
    } catch (error) {
      if ((error instanceof ClientSystemsError || error instanceof BacError) && !response.headersSent) return send(response, error.status, { error: error.message });
      if (error instanceof StaffCosmeticsError || error instanceof ChatError) {
        if (!response.headersSent) send(response, error.status, { error: error.message });
        else response.end();
        return;
      }
      // Responses and logs never include access tokens, bearer tokens, names, UUIDs or request bodies.
      if (error instanceof PrivateSyncError && !response.headersSent) {
        return send(response, error.status, { error: error.message, revision: error.revision });
      }
      if (!response.headersSent) send(response, error instanceof HttpError || error instanceof RankError || error instanceof FriendError || error instanceof SprayError || error instanceof ConfigError || error instanceof CommunityError || error instanceof HologramError || error instanceof PremiumError ? error.status : 503, { error: error instanceof HttpError || error instanceof RankError || error instanceof FriendError || error instanceof SprayError || error instanceof ConfigError || error instanceof CommunityError || error instanceof HologramError || error instanceof PremiumError ? error.message : 'Service unavailable' });
      else response.end();
    }
  });
  server.requestTimeout = 10_000; server.headersTimeout = 10_000; server.keepAliveTimeout = 5000; server.maxRequestsPerSocket = 100;
  const timer = setInterval(cleanup, 60_000); timer.unref();
  const notices = setInterval(() => void bac.notify(), 30_000); notices.unref();
  server.on('close', () => { clearInterval(timer); clearInterval(notices); cosmeticActivity.close(); });
  launcherSocial.attach(server);
  return { server, flush: () => Promise.all([persist, rankStore.flush(), social.flush(), configStore.flush(),community.flush(),premium.flush(),launcherSocial.flush(),clientSystems.flush(),bac.flush()]) };
}

if (process.argv[1] && pathToFileURL(resolve(process.argv[1])).href === import.meta.url) {
  const adminKey = process.env.RANK_ADMIN_KEY_FILE ? (await readFile(process.env.RANK_ADMIN_KEY_FILE, 'utf8')).trim() : '';
  const bacOptions = {
    key: process.env.BAC_BOT_KEY_FILE ? (await readFile(process.env.BAC_BOT_KEY_FILE, 'utf8')).trim() : '',
    staff: process.env.BAC_STAFF_FILE ? JSON.parse(await readFile(process.env.BAC_STAFF_FILE, 'utf8')) : {},
    webhook: process.env.BAC_WEBHOOK_FILE ? (await readFile(process.env.BAC_WEBHOOK_FILE, 'utf8')).trim() : '',
    deviceKey: process.env.BAC_DEVICE_KEY_FILE ? (await readFile(process.env.BAC_DEVICE_KEY_FILE, 'utf8')).trim() : '',
    privateDiscordLog: process.env.BAC_DISCORD_PRIVATE_LOG === '1',
  };
  const { server, flush } = await createService({ trustProxy: process.env.TRUST_PROXY === '1', adminKey, bacOptions });
  const port = Number(process.env.PORT ?? 8080), host = process.env.HOST ?? '127.0.0.1';
  if (!Number.isInteger(port) || port < 1 || port > 65535) throw new Error('Invalid PORT');
  server.listen(port, host, () => console.log(`Titans cosmetics listening on ${host}:${port}`));
  const stop = () => { server.close(async () => { await flush(); process.exit(0); }); server.closeIdleConnections(); };
  process.once('SIGTERM', stop); process.once('SIGINT', stop);
}
