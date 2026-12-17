package org.badlion.anticheat.paper;

/** Integrates confirmed ground movement around an open server container. */
final class ContainerMovement {
    private long opened = -1;
    private long lastMove = -1;
    private long windowStart = -1;
    private double distance;

    void opened(long now) {
        opened = now;
        resetMotion();
    }

    void closed() {
        opened = -1;
        resetMotion();
    }

    boolean active() {
        return opened >= 0;
    }

    void sample(long now, double horizontalDelta) {
        if (!active()) return;
        if (!Double.isFinite(horizontalDelta) || horizontalDelta < 0 || horizontalDelta > 1.25) {
            resetMotion();
            return;
        }
        if (windowStart < 0 || now - windowStart >= 1_000 || now - lastMove > 250) {
            windowStart = now;
            distance = 0;
        }
        distance += horizontalDelta;
        lastMove = now;
    }

    double distanceAtClick(long now) {
        if (!active() || windowStart < 0 || now - opened < 500 || now - lastMove > 150
            || now - windowStart < 300 || now - windowStart >= 1_000) return 0;
        return distance;
    }

    void resetMotion() {
        distance = 0;
        lastMove = -1;
        windowStart = -1;
    }
}
