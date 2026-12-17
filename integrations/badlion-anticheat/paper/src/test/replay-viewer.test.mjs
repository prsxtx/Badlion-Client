import assert from 'node:assert/strict';
import { createHash, webcrypto } from 'node:crypto';
import { readFile } from 'node:fs/promises';
import test from 'node:test';
import vm from 'node:vm';

const source = await readFile(new URL('../main/resources/replay-viewer.html', import.meta.url), 'utf8');

class Element {
  constructor() {
    this.files = [];
    this.children = [];
    this.textContent = '';
  }
  replaceChildren(...children) { this.children = children; }
  append(...children) { this.children.push(...children); }
  add(option) { this.children.push(option); }
  getContext() { return new Proxy({}, { get: () => () => {} }); }
}

function viewer() {
  const fields = new Map();
  const getElementById = id => {
    if (!fields.has(id)) fields.set(id, new Element());
    return fields.get(id);
  };
  class Option {
    constructor(name, value) { Object.assign(this, { name, value }); }
  }
  vm.runInNewContext(source.match(/<script>([\s\S]+)<\/script>/)[1], {
    document: { getElementById, createElement: () => new Element() },
    Option,
    crypto: webcrypto,
    TextDecoder,
    requestAnimationFrame: () => {},
  });
  return getElementById;
}

test('loads a verified replay, switches players and refuses a mismatched checksum', async () => {
  const field = viewer();
  const alice = { uuid: 'alice', name: 'Alice', world: 'w', x: 1, y: 64, z: 2, yaw: 0, ping: 20 };
  const bob = { ...alice, uuid: 'bob', name: 'Bob', x: 3, ping: 35 };
  const data = { format: 1, case: 'b1', subject: 'alice',
    frames: [{ at: 100, tps: 20, players: [alice, bob] }, { at: 300, tps: 20, players: [alice, bob] }],
    events: [{ at: 300, actor: 'bob', type: 'damage', target: 'alice' }],
    observations: [{ at: 300, check: 'BLOCK_BREAK_RATE', level: 'INFO', value: 81, limit: 80 }] };
  const replay = JSON.stringify(data);
  field('file').files = [new Blob([replay])];
  const checksum = createHash('sha256').update(replay).digest('hex');
  field('checksum').files = [new Blob([checksum])];
  await field('file').onchange();
  assert.match(field('status').textContent, /Fall b1.*Prüfsumme stimmt überein/);
  assert.equal(field('player').children.length, 2);
  assert.match(field('stats').textContent, /20 ms/);
  assert.match(field('findings').children[0].children[0].textContent, /BLOCK_BREAK_RATE/);
  field('player').value = 'bob';
  field('player').onchange();
  assert.match(field('stats').textContent, /1 registrierte Schadensereignisse.*35 ms/);
  const [event] = field('events').children;
  event.children[0].onclick();
  assert.match(field('status').textContent, /0\.2 s/);

  field('checksum').files = [new Blob(['0'.repeat(64)])];
  await field('checksum').onchange();
  assert.match(field('status').textContent, /Prüfsumme stimmt nicht überein/);
  assert.equal(field('play').disabled, true);
  assert.equal(field('events').children.length, 0);
  assert.equal(field('findings').children.length, 0);
});
