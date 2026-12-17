package org.badlion.titans.cosmetics;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/** Bounded CPU-only mesh preparation. Render callers never build or wait for geometry. */
public final class AsyncRenderCache<K, V> implements AutoCloseable {
    private static final class Slot<V> {
        Object frame;
        V ready;
        boolean pending;
        long touched;
    }
    private final LinkedHashMap<K, Slot<V>> slots = new LinkedHashMap<>(32, .75f, true);
    private static final AtomicLong THREAD_IDS = new AtomicLong();
    private static final AtomicLong JOB_IDS = new AtomicLong();
    private static final ThreadLocal<Integer> PRIORITY = ThreadLocal.withInitial(() -> 1);
    private abstract static class QueuedTask implements Runnable, Comparable<QueuedTask> {
        final int priority; final long sequence = JOB_IDS.incrementAndGet();
        QueuedTask(int priority) { this.priority = Math.max(0, Math.min(3, priority)); }
        @Override public int compareTo(QueuedTask other) { int value = Integer.compare(priority, other.priority); return value != 0 ? value : Long.compare(sequence, other.sequence); }
    }
    private static final java.util.concurrent.CopyOnWriteArrayList<java.lang.ref.WeakReference<AsyncRenderCache<?,?>>> CACHES = new java.util.concurrent.CopyOnWriteArrayList<>();
    // All cosmetic categories share this budget. Seeing many new players cannot
    // start a separate CPU-saturating pool for hats, capes, wings and effects.
    private static final ThreadPoolExecutor WORKERS = new ThreadPoolExecutor(2, 2, 0, TimeUnit.MILLISECONDS,
        new PriorityBlockingQueue<>(32), runnable -> {
            Thread thread = new Thread(runnable, "badlion-cosmetic-worker-" + THREAD_IDS.incrementAndGet());
            thread.setDaemon(true); thread.setPriority(Thread.NORM_PRIORITY - 2); return thread;
        });
    private final Set<Runnable> jobs = Collections.newSetFromMap(new IdentityHashMap<>());
    private final int capacity;
    private final int maxPending;
    private boolean closed;
    private long epoch;
    private final AtomicLong builds = new AtomicLong();

    public AsyncRenderCache(int capacity, int pending, String name) {
        if (capacity < 1 || pending < 1) throw new IllegalArgumentException("Cache bounds");
        this.capacity = capacity; this.maxPending = pending + 1;
        CACHES.add(new java.lang.ref.WeakReference<>(this));
    }
    public synchronized V request(K style, Object frame, Supplier<V> build) {
        return request(style, frame, PRIORITY.get(), build);
    }
    public static <T> T withPriority(int priority, Supplier<T> action) {
        int previous = PRIORITY.get(); PRIORITY.set(priority);
        try { return action.get(); } finally { PRIORITY.set(previous); }
    }
    public synchronized V request(K style, Object frame, int priority, Supplier<V> build) {
        Slot<V> slot = slots.get(style);
        if (slot == null) {
            slot = new Slot<>();
            slots.put(style, slot);
            while (slots.size() > capacity) slots.remove(slots.keySet().iterator().next());
        }
        slot.touched = System.nanoTime();
        if (slot.pending || Objects.equals(slot.frame, frame) || closed || jobs.size() >= maxPending) return slot.ready;
        Slot<V> target = slot;
        long generation = epoch;
        slot.pending = true;
        Runnable task = new QueuedTask(priority) {
            @Override public void run() {
                V value = null;
                try { value = Objects.requireNonNull(build.get()); builds.incrementAndGet(); }
                catch (RuntimeException ignored) { /* Invalid geometry cannot stall the render thread. */ }
                finally {
                    synchronized (AsyncRenderCache.this) {
                        jobs.remove(this);
                        if (epoch == generation && slots.get(style) == target) {
                            if (value != null) target.ready = value;
                            target.frame = frame;
                            target.pending = false;
                        }
                    }
                }
            }
        };
        jobs.add(task);
        try {
            synchronized (WORKERS) {
                if (WORKERS.getQueue().size() >= 32) throw new RejectedExecutionException("Cosmetic work queue full");
                WORKERS.execute(task);
            }
        }
        catch (RejectedExecutionException busy) { jobs.remove(task); slot.pending = false; }
        return slot.ready;
    }
    public synchronized void clear() {
        epoch++; slots.clear();
        jobs.removeIf(job -> WORKERS.getQueue().remove(job));
    }
    public synchronized void trimTo(int remaining) {
        if (remaining < 0) throw new IllegalArgumentException("Cache bound");
        while (slots.size() > remaining) slots.remove(slots.keySet().iterator().next());
    }
    public synchronized int size() { return slots.size(); }
    private synchronized void prune(long now, long idleNanos) { slots.values().removeIf(slot -> now - slot.touched >= idleNanos); }
    public static void pruneIdle(long now, long idleNanos) {
        if (idleNanos < 0) throw new IllegalArgumentException("Idle time");
        for (var reference : CACHES) {
            var cache = reference.get();
            if (cache == null) CACHES.remove(reference); else cache.prune(now, idleNanos);
        }
    }
    public synchronized int pending() { return jobs.size(); }
    public long builds() { return builds.get(); }
    @Override public synchronized void close() { closed = true; clear(); }
}
