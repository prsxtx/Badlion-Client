import { createHash, randomUUID } from 'node:crypto';
import { mkdir, readFile, rename, writeFile } from 'node:fs/promises';
import { dirname } from 'node:path';

export const CAPABILITIES = Object.freeze(['autotool', 'fastbreak', 'scaffold', 'backtrack', 'tickbase', 'tpaura', 'triggerbot', 'aimbot', 'chams', 'esp', 'eagle', 'keepsprint', 'nojumpdelay', 'reach', 'nohitdelay', 'velocity']);
export const FEATURES = Object.freeze(['cosmeticEffects', 'clothCapes', 'sprays', 'performanceRecording']);
export class ClientSystemsError extends Error {
  constructor(status, message) { super(message); this.status = status; }
}
const fail = (status, message) => { throw new ClientSystemsError(status, message); };
const identity = value => typeof value === 'string' && /^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/u.test(value);
const text = (value, max) => typeof value === 'string' && value.trim().length > 0 && value.length <= max && !/[\x00-\x08\x0b\x0c\x0e-\x1f]/u.test(value);
const clean = value => value.replace(/(?:Bearer\s+|access[_-]?token\s*[:=]\s*|password\s*[:=]\s*)[^\s,;]+/giu, '[redacted]');

/** Durable, serialized control changes. Defaults preserve the previously released behaviour. */
export async function createClientSystems({ file = null, now = Date.now, rank }) {
  let state = { format: 1, revision: 0, flags: {}, permissions: {}, issues: [], audit: [] };
  if (file) {
    try {
      const raw = await readFile(file, 'utf8');
      if (raw.length > 8_000_000) throw Error('Client systems database exceeds size limit');
      const stored = JSON.parse(raw);
      if (stored.format !== 1 || !Number.isSafeInteger(stored.revision) || stored.revision < 0 || !stored.flags || !stored.permissions || !Array.isArray(stored.issues) || !Array.isArray(stored.audit)) throw Error('Invalid client systems database');
      state = stored;
    } catch (error) { if (error.code !== 'ENOENT') throw error; }
  }
  let queue = Promise.resolve();
  const commit = action => {
    const operation = queue.then(async () => {
      const draft = structuredClone(state);
      const result = action(draft);
      if (file) {
        await mkdir(dirname(file), { recursive: true });
        await writeFile(file + '.tmp', JSON.stringify(draft), { mode: 0o600 });
        await rename(file + '.tmp', file);
      }
      state = draft; return result;
    });
    queue = operation.catch(() => {}); return operation;
  };
  const audit = (draft, actor, action, details) => {
    draft.audit.push({ id: randomUUID(), at: now(), actor, action, details, revision: draft.revision });
    draft.audit = draft.audit.slice(-2000);
  };
  const expected = (draft, value) => {
    if (!Number.isSafeInteger(value) || value !== draft.revision) fail(409, 'Control settings changed; reload before saving');
    draft.revision++;
  };
  function policy(owner) {
    if (!identity(owner)) fail(401, 'Authentication required');
    const role = rank(owner).rank;
    const permissions = Object.fromEntries(CAPABILITIES.map(key => [key, role === 'owner' || role === 'admin' && state.permissions[owner]?.[key] !== false]));
    const features = Object.fromEntries(FEATURES.map(key => {
      const flag = state.flags[key];
      const bucket = createHash('sha256').update(key + ':' + owner).digest().readUInt32BE() % 10_000;
      return [key, !flag || flag.enabled && bucket < flag.percent * 100];
    }));
    return { revision: state.revision, features, permissions };
  }
  function configure(input, actor = 'release-administrator') {
    if (!input || typeof input !== 'object') fail(400, 'Invalid control change');
    return commit(draft => {
      expected(draft, input.expectedRevision);
      if (input.action === 'feature') {
        if (!FEATURES.includes(input.feature) || typeof input.enabled !== 'boolean' || !Number.isInteger(input.percent) || input.percent < 0 || input.percent > 100) fail(422, 'Invalid rollout');
        const rule = { enabled: input.enabled, percent: input.percent };
        draft.flags[input.feature] = rule;
        audit(draft, actor, 'feature', { feature: input.feature, ...rule });
      } else if (input.action === 'permissions') {
        if (!identity(input.uuid) || !input.permissions || Array.isArray(input.permissions) || Object.entries(input.permissions).some(([key, value]) => !CAPABILITIES.includes(key) || typeof value !== 'boolean')) fail(422, 'Invalid module permissions');
        if (!Object.hasOwn(draft.permissions, input.uuid) && Object.keys(draft.permissions).length >= 5000) fail(503, 'Permission capacity reached');
        if (Object.keys(input.permissions).length) draft.permissions[input.uuid] = { ...input.permissions };
        else delete draft.permissions[input.uuid];
        audit(draft, actor, 'permissions', { uuid: input.uuid, permissions: input.permissions });
      } else fail(422, 'Unknown control action');
      return { revision: draft.revision };
    });
  }
  async function submitIssue(owner, input) {
    if (!identity(owner) || !input || !text(input.title, 120) || !text(input.steps, 4000) || !text(input.clientVersion, 96) || !text(input.minecraft, 32)) fail(422, 'Title, version and reproduction steps are required');
    return commit(draft => {
      if (draft.issues.filter(issue => issue.owner === owner && now() - issue.createdAt < 86_400_000).length >= 10) fail(429, 'Daily issue limit reached');
      if (draft.issues.length >= 1000) fail(503, 'Issue capacity reached');
      const issue = { id: randomUUID(), owner, title: clean(input.title.trim()), steps: clean(input.steps.trim()), clientVersion: input.clientVersion, minecraft: input.minecraft, status: 'open', createdAt: now(), updatedAt: now() };
      draft.issues.push(issue); return { id: issue.id, status: issue.status };
    });
  }
  function updateIssue(input) {
    return commit(draft => {
      const issue = draft.issues.find(issue => issue.id === input.id);
      if (!issue) fail(404, 'Issue not found');
      if (!['open', 'investigating', 'fixed', 'closed'].includes(input.status)) fail(422, 'Invalid issue state');
      issue.status = input.status; issue.updatedAt = now();
      if (input.fixedIn != null) { if (!text(input.fixedIn, 32)) fail(422, 'Invalid fixed version'); issue.fixedIn = input.fixedIn; }
      audit(draft, 'release-administrator', 'issue', { id: issue.id, status: issue.status, fixedIn: issue.fixedIn });
      return { ...issue };
    });
  }
  function recordCatalog(hash, counts) {
    if (!/^[a-f0-9]{64}$/u.test(hash) || !counts || Object.values(counts).some(value => !Number.isSafeInteger(value) || value < 0)) fail(422, 'Invalid catalog observation');
    if (state.catalogHash === hash) return Promise.resolve();
    return commit(draft => {
      if (draft.catalogHash === hash) return;
      const previous = draft.catalogHash ?? null;
      draft.catalogHash = hash;
      audit(draft, 'service-start', 'catalog', { previous, hash, counts: structuredClone(counts) });
    });
  }
  return { policy, configure, submitIssue, updateIssue,
    recordCatalog,
    issues: owner => structuredClone(state.issues.filter(issue => !owner || issue.owner === owner)),
    inspect: () => structuredClone({ revision: state.revision, flags: state.flags, permissions: state.permissions, capabilities: CAPABILITIES, features: FEATURES, audit: state.audit }),
    flush: () => queue };
}
