package org.badlion.titans.cosmetics;

/** Small render-thread sampler with hysteresis; no telemetry or game-state changes. */
public final class RenderLoad {
    private final long[] samples = new long[120];
    private int cursor, count;
    private long next, healthySince;
    private volatile boolean pressured;
    private volatile double p95Millis;
    public void sample(long nanos, long now) {
        if (nanos <= 0 || nanos > 250_000_000L) return;
        samples[cursor] = nanos; cursor = (cursor + 1) % samples.length;
        count = Math.min(samples.length, count + 1);
        if (count < 30 || now < next) return;
        next = now + 500_000_000L;
        long[] ordered = java.util.Arrays.copyOf(samples, count); java.util.Arrays.sort(ordered);
        p95Millis = ordered[(count - 1) * 95 / 100] / 1e6;
        if (p95Millis > 25) { pressured = true; healthySince = 0; }
        else if (p95Millis < 18) {
            if (healthySince == 0) healthySince = now;
            if (now - healthySince >= 5_000_000_000L) pressured = false;
        } else healthySince = 0;
    }
    public boolean pressured() { return pressured; }
    public double p95Millis() { return p95Millis; }
    public void reset() { cursor = count = 0; next = healthySince = 0; pressured = false; p95Millis = 0; }
}
