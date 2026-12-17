import assert from 'node:assert/strict';
import { once } from 'node:events';
import { resolve } from 'node:path';
import { pathToFileURL } from 'node:url';

const { createService } = await import(pathToFileURL(resolve('server.mjs')));
const ids = JSON.parse(process.env.CAPE_IMPORT_IDS ?? '[]');
assert.ok(ids.length > 0 && ids.every(id => /^collection\/imported_[a-z0-9_]+$/.test(id)));
const uuid = '00000000-0000-4000-8000-000000000001';
const identity = { id: uuid, name: 'CapeFixture' };
const service = await createService({
  file: null,
  verifySession: async name => name === identity.name ? identity : null,
  rateLimit: 2 * ids.length + 20,
});
service.server.listen(0, '127.0.0.1');
await once(service.server, 'listening');
const base = 'http://127.0.0.1:' + service.server.address().port;
let token;
async function request(path, method = 'GET', body) {
  const response = await fetch(base + path, {
    method,
    headers: {
      ...(body ? { 'Content-Type': 'application/json' } : {}),
      ...(token ? { Authorization: 'Bearer ' + token } : {}),
    },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  assert.equal(response.status, 200, path);
  return response.json();
}

try {
  const catalog = await request('/v1/catalog');
  for (const id of ids) assert.ok(catalog.capes.includes(id), id);
  const challenge = await request('/v1/auth/challenge', 'POST', { uuid, name: identity.name });
  ({ token } = await request('/v1/auth/verify', 'POST', { challengeId: challenge.challengeId }));
  for (const cape of ids) {
    await request('/v1/profile', 'PUT', { cape });
    const { profiles } = await request('/v1/profiles', 'POST', { uuids: [uuid] });
    assert.equal(profiles[uuid].cape, cape);
  }
  console.log(`Verified ${ids.length} catalogue IDs and profile round trips with an isolated fixture.`);
} finally {
  service.server.close();
  service.server.closeAllConnections();
  await once(service.server, 'close');
  await service.flush();
}
