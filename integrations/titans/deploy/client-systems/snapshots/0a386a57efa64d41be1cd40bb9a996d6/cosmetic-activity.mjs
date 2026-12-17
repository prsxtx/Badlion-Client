import { randomBytes } from 'node:crypto';

/** Keeps short public actions in memory; an unchanged wardrobe never produces an event. */
export function createCosmeticActivity({ now = Date.now, readProfile, waitMillis = 25_000 }) {
  const epoch = randomBytes(16).toString('hex');
  const changed = new Map();
  const signatures = new Map();
  const waiters = new Set();
  let revision = 0;

  function action(player) {
    const profile = readProfile(player);
    const wardrobe = profile?.wardrobe;
    const premium = profile?.premium;
    return {
      player,
      emote: wardrobe?.emote ?? null,
      emoteNonce: wardrobe?.emoteNonce ?? 0,
      emoteAge: wardrobe?.emoteAge ?? 6000,
      petTrick: premium?.petTrick ?? 'none',
      trickNonce: premium?.trickNonce ?? 0,
      trickAge: premium?.trickAge ?? 6000,
    };
  }

  function packet(players, cursor) {
    const match = typeof cursor === 'string' && /^([a-f0-9]{32})\/(\d{1,16})$/.exec(cursor);
    const since = match && match[1] === epoch && Number(match[2]) <= revision ? Number(match[2]) : null;
    const events = [];
    for (const player of players) {
      if (since !== null && (changed.get(player)?.revision ?? 0) <= since) continue;
      const current = action(player);
      if (since !== null || current.emote && current.emoteAge < 6000 || current.petTrick !== 'none' && current.trickAge < 6000) events.push(current);
    }
    return { cursor: `${epoch}/${revision}`, events };
  }

  function publish(player) {
    const current = action(player);
    const signature = JSON.stringify([current.emote, current.emoteNonce, current.petTrick, current.trickNonce]);
    if (signatures.get(player) === signature) return;
    signatures.set(player, signature);
    changed.delete(player);
    changed.set(player, { revision: ++revision, at: now() });
    for (const waiter of waiters) {
      if (waiter.players.has(player)) waiter.finish(packet(waiter.players, waiter.cursor));
    }
  }

  function wait(players, cursor, signal) {
    const current = packet(players, cursor);
    if (current.events.length || typeof cursor !== 'string' || !cursor.startsWith(epoch + '/') || signal.aborted) return Promise.resolve(current);
    if (waiters.size >= 2048) throw Object.assign(new Error('Activity service busy'), { status: 503 });
    return new Promise(resolve => {
      const waiter = { players: new Set(players), cursor, finish };
      const timer = setTimeout(() => finish(packet(players, cursor)), waitMillis);
      timer.unref();
      const aborted = () => finish({ cursor: `${epoch}/${revision}`, events: [] });
      function finish(value) {
        if (!waiters.delete(waiter)) return;
        clearTimeout(timer);
        signal.removeEventListener('abort', aborted);
        resolve(value);
      }
      waiters.add(waiter);
      signal.addEventListener('abort', aborted, { once: true });
      if (signal.aborted) aborted();
    });
  }

  function prune() {
    for (const [player, entry] of changed) {
      if (now() - entry.at > 120_000 || changed.size > 20_000) {
        changed.delete(player);
        signatures.delete(player);
      }
    }
  }

  function close() { for (const waiter of waiters) waiter.finish({ cursor: `${epoch}/${revision}`, events: [] }); }
  return { publish, wait, prune, close };
}
