package org.badlion.client.performance;

/** Deterministic known distributions, wrap-around, invalid samples and session totals. */
public final class FrameWindowTest {
    public static void main(String[] args) {
        FrameWindow window = new FrameWindow(100);
        for (int i = 1; i <= 100; i++) window.sample(i * 1_000_000L);
        var first = window.snapshot();
        require(first.medianMillis() == 50 && first.p95Millis() == 95 && first.p99Millis() == 99);
        require(first.slowFrames() == 50 && first.frames() == 100);
        require(Math.abs(first.fps() - 1000.0 / 50.5) < .00001);
        window.sample(5_000_000L);
        var wrapped = window.snapshot();
        require(wrapped.samples() == 100 && wrapped.frames() == 101);
        require(wrapped.timelineMillis()[0] == 2 && wrapped.timelineMillis()[99] == 5);
        window.sample(0); window.sample(-1); window.sample(2_000_000_001L);
        require(window.snapshot().frames() == 101);
        wrapped.timelineMillis()[0] = 9999;
        require(window.snapshot().timelineMillis()[0] == 2);
        window.reset(); require(window.snapshot().samples() == 0 && window.snapshot().frames() == 0);
        System.out.println("FRAME_WINDOW_PASS");
    }
    private static void require(boolean value) { if (!value) throw new AssertionError(); }
}
