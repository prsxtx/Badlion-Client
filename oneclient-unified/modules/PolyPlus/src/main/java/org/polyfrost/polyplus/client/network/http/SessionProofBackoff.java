package org.polyfrost.polyplus.client.network.http;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/** Limits background service retries only. Minecraft's interactive server login is independent. */
final class SessionProofBackoff {
    private final LongSupplier clock;
    private UUID account;
    private byte[] fingerprint;
    private int failures;
    private long retryAt;

    SessionProofBackoff() { this(System::nanoTime); }
    SessionProofBackoff(LongSupplier clock) { this.clock = clock; }

    synchronized boolean paused(UUID id, String token) {
        return matches(id, token) && clock.getAsLong() - retryAt < 0;
    }

    synchronized void failed(UUID id, String token, boolean rejected) {
        if (!matches(id, token)) {
            account = id;
            fingerprint = digest(token);
            failures = 0;
        }
        failures = Math.min(failures + 1, 7);
        long seconds = rejected ? Math.min(300L, 30L << (failures - 1)) : Math.min(60L, 2L << (failures - 1));
        retryAt = clock.getAsLong() + TimeUnit.SECONDS.toNanos(seconds);
    }

    synchronized void succeeded() {
        account = null;
        fingerprint = null;
        failures = 0;
    }

    private boolean matches(UUID id, String token) {
        return id.equals(account) && MessageDigest.isEqual(fingerprint, digest(token));
    }

    private static byte[] digest(String token) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }
}
