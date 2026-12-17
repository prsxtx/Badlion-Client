import test from 'node:test';
import assert from 'node:assert/strict';
import { createCosmeticActivity } from '../cosmetic-activity.mjs';

test('emote start and stop wake only subscribed players while heartbeat updates stay silent', async () => {
  const profiles = new Map();
  const activity = createCosmeticActivity({ readProfile: player => profiles.get(player), waitMillis: 100 });
  const watched = new Set(['alice']);
  const first = await activity.wait(watched, null, new AbortController().signal);
  let resolved = false;
  const pending = activity.wait(watched, first.cursor, new AbortController().signal).then(value => { resolved = true; return value; });
  profiles.set('bob', { wardrobe: { emote: 'wave', emoteNonce: 1, emoteAge: 0 } });
  activity.publish('bob');
  await new Promise(resolve => setTimeout(resolve, 10));
  assert.equal(resolved, false);
  profiles.set('alice', { wardrobe: { emote: 'dance', emoteNonce: 2, emoteAge: 0 } });
  activity.publish('alice');
  const started = await pending;
  assert.equal(started.events.length, 1);
  assert.equal(started.events[0].emote, 'dance');
  assert.equal(started.events[0].emoteNonce, 2);

  const controller = new AbortController();
  resolved = false;
  const unchanged = activity.wait(watched, started.cursor, controller.signal).then(value => { resolved = true; return value; });
  profiles.set('alice', { wardrobe: { emote: 'dance', emoteNonce: 2, emoteAge: 500 } });
  activity.publish('alice');
  await new Promise(resolve => setTimeout(resolve, 10));
  assert.equal(resolved, false);
  profiles.delete('alice');
  activity.publish('alice');
  const stopped = await unchanged;
  assert.equal(stopped.events[0].emote, null);
  assert.equal(stopped.events[0].emoteAge, 6000);
  activity.close();
});

test('cancellation, late subscriptions and service restart recover without replaying expired actions', async () => {
  const activity = createCosmeticActivity({ readProfile: () => ({ wardrobe: { emote: 'wave', emoteNonce: 9, emoteAge: 6000 } }) });
  const first = await activity.wait(new Set(['alice']), 'a'.repeat(32) + '/99', new AbortController().signal);
  assert.deepEqual(first.events, []);
  const cancel = new AbortController();
  const pending = activity.wait(new Set(['alice']), first.cursor, cancel.signal);
  cancel.abort();
  assert.deepEqual((await pending).events, []);
  activity.close();
});
