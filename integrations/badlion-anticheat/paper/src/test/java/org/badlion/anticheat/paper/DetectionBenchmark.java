package org.badlion.anticheat.paper;

import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;

/** Reproducible CPU workload for the data models. It does not start Paper or connect clients. */
public final class DetectionBenchmark {
    private static final int RUNS = 2_000;

    public static void main(String[] args) {
        System.out.println("players,expanded,synthetic_ticks,p50_ms,p95_ms,max_ms,observations");
        for (int size : new int[] {10, 50, 100, 250, 500, 1_000}) {
            run(size, false);
            run(size, true);
        }
    }

    private static void run(int size, boolean expanded) {
        var players = new PlayerObservations[size];
        var containers = new ContainerMovement[size];
        var ids = new UUID[size];
        for (int i = 0; i < size; i++) {
            players[i] = new PlayerObservations();
            containers[i] = new ContainerMovement();
            if (i % 5 == 0) containers[i].opened(0);
            ids[i] = new UUID(0, i);
        }
        var engine = new RiskEngine();
        var box = new ObservationGeometry.Box(3, 0, -.3, 3.6, 1.8, .3);
        var eye = new ObservationGeometry.Point(0, 1.6, 0);
        var direction = new ObservationGeometry.Point(.5, 0, .8);
        long[] times = new long[RUNS];
        for (int step = -400; step < RUNS; step++) {
            long start = System.nanoTime();
            long now = (step + 400L) * 50;
            for (int i = 0; i < size; i++) {
                var player = players[i];
                int ping = 30 + (step + i + 400) % 80;
                double jitter = player.pingVariation(ping, now);
                if (player.movementSampleDue(now)) {
                    player.unsupportedDuration(new PlayerObservations.Position(now, i, 70, 0, 0, 0, false), true);
                }
                if ((step + i) % 8 == 0) player.landedHit(ids[(i + 1) % size], now);
                if (expanded) {
                    if (containers[i].active()) containers[i].sample(now, .15);
                    if ((step + i) % 17 == 0) {
                        engine.observe(ids[i], RiskEngine.Check.STABLE_TARGET_LOOK_ANGLE, box.angularMiss(eye, direction, .35), 32,
                            ping, 20, jitter, 8, now, DetectionMode.OBSERVE);
                    }
                    if ((step + i) % 53 == 0) {
                        engine.observe(ids[i], RiskEngine.Check.CONTAINER_CLICK_WITH_MOVEMENT, containers[i].distanceAtClick(now), 2.5,
                            ping, 20, jitter, 8, now, DetectionMode.OBSERVE);
                    }
                }
                if ((step + i) % 97 == 0) {
                    engine.observe(ids[i], RiskEngine.Check.BLOCK_PLACEMENT_RATE, 46, 40,
                        ping, 20, jitter, now, DetectionMode.OBSERVE);
                }
            }
            if (step % 20 == 0) engine.expire(now);
            if (step >= 0) times[step] = System.nanoTime() - start;
        }
        Arrays.sort(times);
        System.out.printf(Locale.ROOT, "%d,%s,%d,%.4f,%.4f,%.4f,%d%n", size, expanded, RUNS,
            times[RUNS / 2] / 1e6, times[(int) (RUNS * .95)] / 1e6, times[RUNS - 1] / 1e6,
            engine.total(RiskEngine.Check.BLOCK_PLACEMENT_RATE) + engine.total(RiskEngine.Check.STABLE_TARGET_LOOK_ANGLE)
                + engine.total(RiskEngine.Check.CONTAINER_CLICK_WITH_MOVEMENT));
    }
}
