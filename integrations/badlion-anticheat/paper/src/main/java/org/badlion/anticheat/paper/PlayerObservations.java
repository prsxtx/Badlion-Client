package org.badlion.anticheat.paper;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.UUID;

final class PlayerObservations {
    private static final int MAX_SAMPLES = 32;
    private static final long ATTACK_WINDOW_MS = 1_000;
    private final ArrayDeque<Hit> hits = new ArrayDeque<>();
    private final ArrayDeque<Position> movement = new ArrayDeque<>();
    private int previousPing = -1;
    private long pingAt;
    private double jitter;
    private long unsupportedSince = -1;
    private double unsupportedMinY;
    private double unsupportedMaxY;

    record Position(long at, double x, double y, double z, float yaw, float pitch, boolean grounded) {}
    record Hit(long at, UUID target) {}
    record CombatSample(int hits, int distinctTargets) {}

    double pingVariation(int ping, long now) {
        if (previousPing < 0 || now - pingAt > 5_000) {
            jitter = 0;
            previousPing = ping;
            pingAt = now;
        } else if (now - pingAt >= 500) {
            jitter = jitter * .75 + Math.abs(previousPing - ping) * .25;
            previousPing = ping;
            pingAt = now;
        }
        return jitter;
    }

    CombatSample landedHit(UUID target, long now) {
        while (!hits.isEmpty() && now - hits.peekFirst().at() >= ATTACK_WINDOW_MS) hits.removeFirst();
        if (hits.size() >= MAX_SAMPLES) hits.removeFirst();
        hits.addLast(new Hit(now, target));
        if (hits.size() < 5) return new CombatSample(hits.size(), 0);
        var targets = new HashSet<UUID>();
        hits.forEach(hit -> targets.add(hit.target()));
        return new CombatSample(hits.size(), targets.size());
    }

    long unsupportedDuration(Position position, boolean hasNearbySupport) {
        if (!movement.isEmpty()) {
            long delta = position.at() - movement.peekLast().at();
            if (delta < 100) return 0;
            if (delta > 400) clearMovement();
        }
        if (movement.size() >= MAX_SAMPLES) movement.removeFirst();
        movement.addLast(position);
        if (position.grounded() || hasNearbySupport || unsupportedSince < 0) {
            unsupportedSince = position.grounded() || hasNearbySupport ? -1 : position.at();
            unsupportedMinY = unsupportedMaxY = position.y();
            return 0;
        }
        unsupportedMinY = Math.min(unsupportedMinY, position.y());
        unsupportedMaxY = Math.max(unsupportedMaxY, position.y());
        if (unsupportedMaxY - unsupportedMinY > .30) {
            unsupportedSince = position.at();
            unsupportedMinY = unsupportedMaxY = position.y();
            return 0;
        }
        return position.at() - unsupportedSince;
    }

    boolean movementSampleDue(long now) {
        return movement.isEmpty() || now - movement.peekLast().at() >= 100;
    }

    void clearMovement() {
        movement.clear();
        unsupportedSince = -1;
    }

    void clearCombat() {
        hits.clear();
    }
}
