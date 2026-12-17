import assert from 'node:assert/strict';
import { WebSocket } from 'ws';

const root = 'https://169.58.79.130';
const health = await fetch(root + '/health').then(response => response.json());
assert(health.version >= 17);
assert(health.capabilities.includes('launcherChat'));
assert.equal((await fetch(root + '/groups')).status, 401);
await new Promise((resolve, reject) => {
  let status;
  const socket = new WebSocket(root.replace('https:', 'wss:') + '/websocket');
  const timeout = setTimeout(() => { reject(new Error('Public websocket check timed out')); socket.terminate(); }, 15_000);
  const finish = error => { clearTimeout(timeout); if (status === 401) resolve(); else reject(error ?? new Error('Anonymous websocket access was not rejected')); };
  socket.on('unexpected-response', (_, response) => { status = response.statusCode; response.resume(); socket.terminate(); });
  socket.on('open', () => { socket.close(); finish(new Error('An anonymous websocket was allowed')); });
  socket.on('error', finish);
  socket.on('close', () => finish());
});
console.log(JSON.stringify({ serviceVersion: health.version, launcherChat: true, anonymousGroupsStatus: 401, anonymousWebsocketStatus: 401 }));
