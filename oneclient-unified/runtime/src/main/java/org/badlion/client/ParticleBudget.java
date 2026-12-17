package org.badlion.client;

/** Shared by client-side particle emitters. Vanilla particles do not spend this budget. */
public final class ParticleBudget {
    private static final int MAX_PER_TICK = 64;
    private static final long WINDOW_NS = 50_000_000L;
    private static final ThreadLocal<ParticleBudget> CLIENT = ThreadLocal.withInitial(ParticleBudget::new);
    private long window;
    private int used;

    public static int extra(int requested) {
        return CLIENT.get().reserve(requested, System.nanoTime());
    }

    public int reserve(int requested, long now) {
        if (now - window >= WINDOW_NS || now < window) {
            window = now;
            used = 0;
        }
        int granted = Math.min(Math.max(requested, 0), MAX_PER_TICK - used);
        used += granted;
        return granted;
    }
}
