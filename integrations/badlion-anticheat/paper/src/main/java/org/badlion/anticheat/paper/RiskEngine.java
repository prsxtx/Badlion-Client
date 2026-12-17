package org.badlion.anticheat.paper;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;

/** Main-thread state for local review. There is no enforcement dependency. */
final class RiskEngine {
    enum Family { COMBAT, MOVEMENT, WORLD, INVENTORY }
    enum Maturity { NOT_IMPLEMENTED, EXPERIMENTAL, OBSERVATION, CALIBRATION, VALIDATED }
    enum Check {
        MELEE_DISTANCE(Family.COMBAT, false),
        STABLE_TARGET_LOOK_ANGLE(Family.COMBAT, true),
        LANDED_ATTACK_RATE(Family.COMBAT, true),
        RAPID_TARGET_SWITCH(Family.COMBAT, true),
        HORIZONTAL_DISPLACEMENT(Family.MOVEMENT, false),
        UNSUPPORTED_HOVER(Family.MOVEMENT, true),
        BLOCK_PLACEMENT_RATE(Family.WORLD, false),
        BLOCK_BREAK_RATE(Family.WORLD, false),
        DISTINCT_PLACEMENT_FACES(Family.WORLD, true),
        PLACEMENT_SUPPORT_DISTANCE(Family.WORLD, true),
        CONTAINER_CLICK_WITH_MOVEMENT(Family.INVENTORY, true);

        final Family family;
        final boolean experimental;
        final Maturity maturity;
        Check(Family family, boolean experimental) {
            this.family = family;
            this.experimental = experimental;
            this.maturity = experimental ? Maturity.EXPERIMENTAL : Maturity.OBSERVATION;
        }
    }

    enum Level { INFO, LOW, MEDIUM, HIGH, CRITICAL }
    record Finding(UUID id, UUID player, long at, Level level, Check check, double measured, double limit,
                   int ping, double tps, List<Family> families, int violations, double confidence, double jitter, double mspt) {}

    private static final int MAX_ACCOUNTS = 1_024;
    private static final int MAX_FINDINGS = 256;
    private static final long COOLDOWN_MS = 5_000;
    private static final long WINDOW_MS = 60_000;
    private static final long DECAY_MS = 15_000;
    private final LinkedHashMap<UUID, Account> accounts = new LinkedHashMap<>(16, .75f, true);
    private final ArrayDeque<Finding> findings = new ArrayDeque<>();
    private final ArrayDeque<Finding> reviewQueue = new ArrayDeque<>();
    private final EnumMap<Check, Long> totals = new EnumMap<>(Check.class);

    Finding observe(UUID player, Check check, double measured, double limit, int ping, double tps, long now) {
        return observe(player, check, measured, limit, ping, tps, 0, now, DetectionMode.OBSERVE);
    }

    Finding observe(UUID player, Check check, double measured, double limit, int ping, double tps,
                    double jitter, long now, DetectionMode mode) {
        return observe(player, check, measured, limit, ping, tps, jitter, 0, now, mode);
    }

    Finding observe(UUID player, Check check, double measured, double limit, int ping, double tps,
                    double jitter, double mspt, long now, DetectionMode mode) {
        if (mode == DetectionMode.DISABLED || mode == DetectionMode.ENFORCE || !Double.isFinite(jitter) || jitter < 0) return null;
        if (!Double.isFinite(measured) || !Double.isFinite(limit) || !Double.isFinite(tps) || measured <= limit
            || !Double.isFinite(mspt) || mspt < 0 || ping < 0) return null;
        var account = accounts.computeIfAbsent(player, ignored -> new Account());
        if (accounts.size() > MAX_ACCOUNTS) accounts.pollFirstEntry();
        account.lastSeen = now;
        var previous = account.signals.get(check);
        if (previous != null && now - previous.lastSeen < COOLDOWN_MS) return null;
        int points = previous == null ? 0 : previous.pointsAt(now);
        int violations = Math.min(5, points + 1);
        account.signals.put(check, new Signal(now, violations));

        var families = EnumSet.noneOf(Family.class);
        var scores = new EnumMap<Family, Integer>(Family.class);
        account.signals.forEach((type, signal) -> {
            int current = signal.pointsAt(now);
            if (current == 0 || type.experimental) return;
            families.add(type.family);
            scores.merge(type.family, current, Math::max);
        });
        double quality = Math.clamp(1.0 - ping / 400.0 - jitter / 100.0 - (20 - Math.min(20, tps)) / 5.0
            - Math.max(0, mspt - 35) / 50.0, 0.05, 1.0);
        Level level = !check.experimental && quality >= .5
            && scores.values().stream().filter(score -> score >= 2).count() >= 2
            ? Level.MEDIUM : (points > 0 ? Level.LOW : Level.INFO);
        var finding = new Finding(UUID.randomUUID(), player, now, level, check, measured, limit,
            ping, tps, List.copyOf(families), violations, quality * (check.experimental ? .5 : 1), jitter, mspt);
        if (findings.size() >= MAX_FINDINGS) findings.removeFirst();
        findings.addLast(finding);
        totals.merge(check, 1L, Long::sum);
        if (mode == DetectionMode.REVIEW && violations >= 2 && finding.confidence() >= .35) {
            if (reviewQueue.size() >= MAX_FINDINGS) reviewQueue.removeFirst();
            reviewQueue.addLast(finding);
        }
        return finding;
    }

    void expire(long now) {
        accounts.values().removeIf(account -> now - account.lastSeen >= WINDOW_MS);
        while (!findings.isEmpty() && now - findings.peekFirst().at() >= WINDOW_MS) findings.removeFirst();
        while (!reviewQueue.isEmpty() && now - reviewQueue.peekFirst().at() >= WINDOW_MS) reviewQueue.removeFirst();
    }

    List<Finding> recent(UUID player, int limit) {
        return recent(findings, player, limit);
    }

    List<Finding> queued(int limit) {
        return recent(reviewQueue, null, limit);
    }

    long total(Check check) {
        return totals.getOrDefault(check, 0L);
    }

    private static List<Finding> recent(ArrayDeque<Finding> source, UUID player, int limit) {
        var result = new ArrayList<Finding>();
        var newestFirst = source.descendingIterator();
        while (newestFirst.hasNext() && result.size() < limit) {
            var finding = newestFirst.next();
            if (player == null || finding.player().equals(player)) result.add(finding);
        }
        return List.copyOf(result);
    }

    private static final class Account {
        private final EnumMap<Check, Signal> signals = new EnumMap<>(Check.class);
        private long lastSeen;
    }

    private record Signal(long lastSeen, int points) {
        int pointsAt(long now) {
            long age = Math.max(0, now - lastSeen);
            return age >= WINDOW_MS ? 0 : Math.max(0, points - (int) (age / DECAY_MS));
        }
    }
}
