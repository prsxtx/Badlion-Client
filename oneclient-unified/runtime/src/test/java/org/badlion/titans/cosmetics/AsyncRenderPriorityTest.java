package org.badlion.titans.cosmetics;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Hold both workers to exercise actual queue ordering, rejection, and teardown. */
public final class AsyncRenderPriorityTest {
    public static void main(String[] args) throws Exception {
        CountDownLatch entered = new CountDownLatch(2), release = new CountDownLatch(1);
        List<Integer> order = Collections.synchronizedList(new ArrayList<>());
        try (var blockers = new AsyncRenderCache<Integer, Integer>(2, 2, "priority-blockers");
             var cache = new AsyncRenderCache<Integer, Integer>(100, 100, "priority-probe")) {
            for (int i = 0; i < 2; i++) blockers.request(i, "first", () -> {
                entered.countDown();
                try { if (!release.await(10, TimeUnit.SECONDS)) throw new AssertionError("worker release timeout"); }
                catch (InterruptedException interrupted) { throw new AssertionError(interrupted); }
                return 1;
            });
            require(entered.await(5, TimeUnit.SECONDS), "both workers started");
            cache.request(1, "first", 3, () -> { order.add(1); return 1; });
            cache.request(2, "first", 3, () -> { order.add(2); return 2; });
            AsyncRenderCache.withPriority(0, () -> cache.request(3, "first", () -> { order.add(3); return 3; }));
            for (int i = 4; i < 100; i++) { int id = i; cache.request(id, "first", 3, () -> { order.add(id); return id; }); }
            require(cache.pending() == 32, "shared queue bounded at 32 pending jobs");
            release.countDown();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (cache.pending() != 0 && System.nanoTime() < deadline) Thread.sleep(5);
            require(cache.pending() == 0 && order.size() == 32, "all accepted jobs finished");
            // Two workers can finish concurrently; the high-priority job must start in the first pair.
            require(order.subList(0, 2).contains(3), "preview priority wins over queued distant jobs");
            require(order.contains(1) && order.contains(2) && !order.contains(99), "over-budget work rejected");
            cache.clear(); require(cache.size() == 0, "clear removes completed entries");
        } finally { release.countDown(); }
        System.out.println("ASYNC_RENDER_PRIORITY_PASS");
    }
    private static void require(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
