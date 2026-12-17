package org.badlion.client.performance;

import java.util.Arrays;

/** Fixed-size frame-time window. Sampling does not allocate or sort on the render path. */
public final class FrameWindow {
    private final long[] nanos;
    private int cursor, size;
    private long frames, elapsed, slow;

    public FrameWindow(int capacity) {
        if (capacity < 2 || capacity > 120_000) throw new IllegalArgumentException("Frame capacity");
        nanos = new long[capacity];
    }
    public synchronized void sample(long duration) {
        // A minimized window or a debugger pause is not a useful render sample.
        if (duration <= 0 || duration > 2_000_000_000L) return;
        nanos[cursor] = duration; cursor = (cursor + 1) % nanos.length;
        size = Math.min(size + 1, nanos.length);
        frames++; elapsed += duration;
        if (duration > 50_000_000L) slow++;
    }
    public synchronized void reset() { cursor = size = 0; frames = elapsed = slow = 0; }
    public synchronized Snapshot snapshot() {
        long[] ordered = new long[size];
        for (int i = 0; i < size; i++) ordered[i] = nanos[Math.floorMod(cursor - size + i, nanos.length)];
        double[] timeline = new double[size];
        for (int i = 0; i < size; i++) timeline[i] = ordered[i] / 1e6;
        Arrays.sort(ordered);
        long total = 0; for (long value : ordered) total += value;
        return new Snapshot(frames, elapsed / 1e9, slow, size, size == 0 ? 0 : 1e9 * size / total,
            percentile(ordered, .5), percentile(ordered, .95), percentile(ordered, .99),
            size == 0 ? 0 : ordered[size - 1] / 1e6, timeline);
    }
    private static double percentile(long[] values, double fraction) {
        return values.length == 0 ? 0 : values[(int)Math.ceil(values.length * fraction) - 1] / 1e6;
    }
    public record Snapshot(long frames, double seconds, long slowFrames, int samples, double fps,
                           double medianMillis, double p95Millis, double p99Millis, double maxMillis,
                           double[] timelineMillis) {}
}
