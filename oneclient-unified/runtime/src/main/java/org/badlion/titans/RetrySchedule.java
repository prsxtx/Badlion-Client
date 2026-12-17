package org.badlion.titans;

/** Bounded monotonic reconnect schedule shared by version adapters. */
public final class RetrySchedule {
    private int failures;
    private long next;
    public synchronized boolean ready() { return System.nanoTime() >= next; }
    public synchronized long remainingMillis() { return Math.max(0, (next - System.nanoTime()) / 1_000_000); }
    public synchronized void succeeded() { failures = 0; next = 0; }
    public synchronized void failed() {
        failed(0);
    }
    public synchronized void failed(long retryAfterMillis) {
        failures = Math.min(6, failures + 1);
        long seconds = Math.min(60, 1L << failures);
        next = System.nanoTime() + Math.max(seconds * 1000, Math.min(120_000, Math.max(0, retryAfterMillis))) * 1_000_000L;
    }
}
