package org.badlion.titans;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.*;
import org.badlion.titans.cosmetics.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;

public final class CosmeticIsolationTest {
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
    public static void main(String[] args) throws Exception {
        UUID a = UUID.fromString("00000000-0000-4000-8000-000000000001");
        UUID b = UUID.fromString("00000000-0000-4000-8000-000000000002");
        CosmeticAccounts accounts = new CosmeticAccounts("{}");
        JsonObject old = new JsonObject(); old.addProperty("look", "original-account-a");
        old.addProperty("outfits", "account-a-outfits");
        check(accounts.activate(a, null, old).get("look").getAsString().equals("original-account-a"), "Legacy look migration");
        check(accounts.activate(b, a, old).entrySet().isEmpty(), "Account B inherited account A");
        JsonObject other = new JsonObject(); other.addProperty("look", "account-b-with-different-hat");
        accounts.put(b, other);
        CosmeticAccounts restarted = new CosmeticAccounts(accounts.toString());
        check(restarted.activate(a, b, other).get("look").getAsString().equals("original-account-a"), "Account A lost its appearance");
        check(restarted.get(b).get("look").getAsString().equals("account-b-with-different-hat"), "Account B lost its appearance");
        JsonObject exposed = restarted.get(a); exposed.addProperty("look", "forged");
        check(!restarted.get(a).get("look").getAsString().equals("forged"), "Mutable profile alias");
        check(restarted.activate(UUID.randomUUID(), null, old).entrySet().isEmpty(), "Legacy data was migrated twice");

        Selection selected = Selection.empty().withHologram("Account A");
        check(selected.withoutPremium() == selected.withoutPremium(), "Expired remote look is rebuilt per render");
        check(selected.withoutLocked(Set.of()) == selected, "Unchanged selection is rebuilt per preview");
        JsonObject copy = selected.json(); copy.getAsJsonObject("wardrobe").addProperty("hatColor", 0);
        check(selected.wardrobeNumber("hatColor") == 0xffffff, "Selection copy aliases source");
        check(selected.toString() == selected.toString(), "Repeated serialization is not cached");

        CountDownLatch started = new CountDownLatch(1), release = new CountDownLatch(1);
        AtomicReference<String> builder = new AtomicReference<>();
        try (AsyncRenderCache<String, String> cache = new AsyncRenderCache<>(4, 2, "cosmetic-test-worker")) {
            long time = System.nanoTime();
            check(cache.request("a", 1, () -> { builder.set(Thread.currentThread().getName()); started.countDown();
                try { release.await(); } catch (InterruptedException e) { throw new RuntimeException(e); } return "a1"; }) == null, "Unready mesh should not block");
            check(started.await(2, TimeUnit.SECONDS), "No geometry worker");
            check(builder.get().startsWith("badlion-cosmetic-worker-"), "Geometry built on the caller");
            check(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - time) < 1000, "Render request blocked");
            release.countDown();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
            String ready;
            do { ready = cache.request("a", 1, () -> {throw new AssertionError("Duplicate geometry build");}); Thread.sleep(1); }
            while (ready == null && System.nanoTime() < deadline);
            check("a1".equals(ready), "Prepared geometry unavailable");
            check(cache.builds() == 1, "Repeated render rebuilt the mesh");
            check(cache.request("b", 1, () -> "b1") == null, "Different cosmetics reused another appearance");
            for (int i=0;i<20;i++) { final int value=i; cache.request("style-"+i, i, () -> "frame-"+value); }
            check(cache.size() <= 4 && cache.pending() <= 3, "Unbounded geometry work");
            cache.clear(); check(cache.size() == 0, "Reset retains another account's pending models");
        } finally { release.countDown(); }
        org.badlion.client.ParticleBudget particles = new org.badlion.client.ParticleBudget();
        check(particles.reserve(20, 0) == 20 && particles.reserve(1000, 1) == 44,
            "Particle emitters must share the same budget");
        check(particles.reserve(10, 49_999_999) == 0 && particles.reserve(10, 50_000_000) == 10,
            "Particle budget failed to recover after one tick");
        RenderLoad load = new RenderLoad();
        long now = 1_000_000_000L;
        for (int i=0;i<150;i++,now+=50_000_000L) load.sample(30_000_000L, now);
        check(load.pressured(), "Slow frames did not enable cosmetic backpressure");
        for (int i=0;i<125;i++,now+=16_000_000L) load.sample(10_000_000L, now);
        check(load.pressured(), "Backpressure oscillates immediately after a short recovery");
        for (int i=0;i<500;i++,now+=16_000_000L) load.sample(10_000_000L, now);
        check(!load.pressured(), "Healthy frames did not restore full detail");
        load.reset(); check(!load.pressured() && load.p95Millis()==0, "World reset retained old frame pressure");

        CountDownLatch oldStarted = new CountDownLatch(1), oldRelease = new CountDownLatch(1);
        try (AsyncRenderCache<String, String> cache = new AsyncRenderCache<>(4, 2, "epoch-test")) {
            cache.request("same", 1, () -> { oldStarted.countDown();
                try { oldRelease.await(); } catch (InterruptedException e) { throw new RuntimeException(e); }
                return "previous world";
            });
            check(oldStarted.await(2, TimeUnit.SECONDS), "Old world job did not start");
            cache.clear(); oldRelease.countDown();
            String ready = null; long deadline = System.nanoTime()+TimeUnit.SECONDS.toNanos(3);
            while (ready==null && System.nanoTime()<deadline) {
                ready=cache.request("same", 1, () -> "new world"); Thread.sleep(1);
            }
            check("new world".equals(ready), "A cleared in-flight job published another world's model");
        } finally { oldRelease.countDown(); }
        profilePolling();
        persistentProfileCache();
        shortActivity();
        System.out.println("COSMETIC_ISOLATION_PASS migration, UUID restart, independent looks, immutable snapshots, asynchronous bounded rendering, roster polling, persistent appearance cache");
    }

    private static void profilePolling() {
        UUID alice = UUID.randomUUID(), bob = UUID.randomUUID();
        long second = TimeUnit.SECONDS.toNanos(1);
        PlayerProfilePoll poll = new PlayerProfilePoll();
        poll.updateRoster(Set.of(alice));
        check(poll.takeDue(0).equals(List.of(alice)), "First roster entry must be due immediately");
        poll.updateRoster(Set.of(alice, bob));
        check(poll.takeDue(second / 2).isEmpty(), "Joining players should be grouped within the batch window");
        check(poll.takeDue(second).equals(List.of(bob)), "A new join must not refetch an existing player");
        check(!poll.updateRoster(Set.of(bob, alice)), "Reordering the roster is not a join");
        check(poll.takeDue(29 * second).isEmpty(), "Stable player checked before 30 seconds");
        check(poll.takeDue(30 * second).equals(List.of(alice)), "Known player missed its 30 second refresh");
        poll.updateRoster(Set.of(bob));
        check(poll.activeFrom(List.of(alice, bob)).equals(List.of(bob)), "A departed player must not accept an in-flight result");
        check(poll.takeDue(31 * second).equals(List.of(bob)), "Known player's interval changed when someone left");
        poll.retry(List.of(bob));
        check(poll.takeDue(32 * second).equals(List.of(bob)), "A failed request must be retryable");
        var crowded = new LinkedHashSet<UUID>();
        for (int i = 0; i < 200; i++) crowded.add(new UUID(0, i));
        poll = new PlayerProfilePoll();
        poll.updateRoster(crowded);
        check(poll.takeDue(0).size() == 128 && poll.takeDue(second).size() == 72, "Large rosters must be split without dropping players");

        poll = new PlayerProfilePoll();
        var tracked = UUID.randomUUID();
        var roster = new LinkedHashSet<>(crowded);
        roster.add(tracked);
        poll.updateRoster(roster);
        var initial = poll.takeDue(0, List.of(tracked));
        check(initial.size() == 128 && initial.get(0).equals(tracked),
                "A nearby player missing from TAB must be in the first batch");
        check(!poll.takeDue(second, List.of(tracked)).contains(tracked), "Nearby request ran before five seconds");
        check(poll.takeDue(4 * second, List.of(tracked)).isEmpty(), "Stable nearby profiles must wait for the refresh interval");
        check(poll.takeDue(5 * second, List.of(tracked)).equals(List.of(tracked)),
                "A nearby player's updated look must be checked in five seconds");
        poll.updateRoster(crowded);
        check(!poll.takeDue(10 * second, List.of(tracked)).contains(tracked),
                "A player removed from the current connection must not be polled");
    }

    private static void persistentProfileCache() throws Exception {
        UUID player = UUID.randomUUID();
        long now = System.currentTimeMillis();
        Path root = Files.createTempDirectory("badlion-cosmetic-cache-test");
        Path file = root.resolve("cosmetics.json");
        try {
            var look = Selection.parse("{\"cape\":\"adin\",\"hologram\":\"hello\",\"wardrobe\":{\"emoteNonce\":123,\"emoteAge\":321}}");
            var profile = new RemoteProfiles.Profile(look, Rank.ADMIN, null, now, System.nanoTime(), Long.MAX_VALUE,
                true, Long.MAX_VALUE, new com.google.gson.JsonObject());
            var looks = CosmeticProfileCache.appearances(Map.of(player, profile), now);
            new CosmeticProfileCache(file).update(looks, List.of(player), now);
            var restarted = new CosmeticProfileCache(file);
            var cached = restarted.load(now + 1000).get(player).look();
            check("adin".equals(cached.id("cape")) && cached.id("hologram") == null && cached.wardrobeNumber("emoteNonce") == 0,
                "Cache did not preserve just the stable look");
            check(!Files.readString(file).contains("rank"), "Rank authority was written to the cache");
            check(new CosmeticProfileCache(file).load(now + 120_000).isEmpty(), "Stale cached look was restored");
            restarted.update(Map.of(), List.of(player), now + 2000);
            check(new CosmeticProfileCache(file).load(now + 2000).isEmpty(), "A removed look survived a confirmed empty response");
            Files.writeString(file, "{broken");
            check(new CosmeticProfileCache(file).load(now).isEmpty(), "A damaged cache must be disposable");
        } finally {
            Files.deleteIfExists(file);
            Files.delete(root);
        }
    }

    private static void shortActivity() {
        UUID player = UUID.randomUUID();
        long now = System.nanoTime();
        Selection look = Selection.empty().withId("cape", "adin");
        var original = new RemoteProfiles.Profile(look, Rank.USER, null, System.currentTimeMillis(), now,
            now + TimeUnit.MINUTES.toNanos(2), false, now, null);
        RemoteProfiles remote = new RemoteProfiles();
        remote.apply(Map.of(player, original), List.of(player));
        String event = "{\"cursor\":\"" + "a".repeat(32) + "/1\",\"events\":[{\"player\":\"" + player
            + "\",\"emote\":\"wave\",\"emoteNonce\":123,\"emoteAge\":0,\"petTrick\":\"none\",\"trickNonce\":0,\"trickAge\":6000}]}";
        var batch = RemoteProfiles.parseActivity(new JsonParser().parse(event).getAsJsonObject(), List.of(player));
        remote.acceptActivity(batch, List.of(player));
        var updated = remote.get(player);
        check("wave".equals(updated.selection().wardrobeId("emote")), "Short emote was not applied immediately");
        check("adin".equals(updated.selection().id("cape")) && updated.effectiveRank() == Rank.USER
            && updated.expires() == original.expires() && updated.premiumValidNanos() == original.premiumValidNanos(),
            "Activity changed the stable appearance or authority lifetime");
        remote.apply(Map.of(player, original), List.of(player), now);
        check("wave".equals(remote.get(player).selection().wardrobeId("emote")), "An older in-flight profile response erased an emote");
        remote.clear();
        remote.acceptActivity(batch, List.of(player));
        check(remote.get(player) == null, "An event alone granted a profile or rank");
        remote.apply(Map.of(player, original), List.of(player), now);
        check("wave".equals(remote.get(player).selection().wardrobeId("emote")), "An event arriving before its profile was lost");
        String stop = event.replace("\"wave\"", "null").replace("\"emoteAge\":0", "\"emoteAge\":6000");
        remote.acceptActivity(RemoteProfiles.parseActivity(new JsonParser().parse(stop).getAsJsonObject(), List.of(player)), List.of(player));
        check(remote.get(player).selection().wardrobeId("emote") == null, "Emote stop did not arrive");
        remote.clear();
        check(remote.get(player) == null, "A server switch retained activity");
    }
}
