package org.badlion.anticheat.paper;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlayerObservationsTest {
    @Test void aFastSequenceAgainstTheSameTargetDoesNotCountAsTargetSwitches() {
        var samples = new PlayerObservations();
        var opponent = UUID.randomUUID();
        for (int i = 0; i < 17; i++) samples.landedHit(opponent, i * 50L);
        assertEquals(new PlayerObservations.CombatSample(18, 1), samples.landedHit(opponent, 900));
        assertEquals(new PlayerObservations.CombatSample(1, 0), samples.landedHit(opponent, 2_000));
    }

    @Test void hoveringNeedsContinuousMeasurementsWithoutSupport() {
        var samples = new PlayerObservations();
        for (int i = 0; i <= 8; i++) samples.unsupportedDuration(position(i * 200L, 70), false);
        assertEquals(1_800, samples.unsupportedDuration(position(1_800, 70), false));
        assertEquals(0, samples.unsupportedDuration(position(2_000, 70), true));
        assertEquals(0, samples.unsupportedDuration(position(2_400, 70), false));
        assertEquals(0, samples.unsupportedDuration(position(2_600, 69.5), false));
        assertEquals(0, samples.unsupportedDuration(position(3_100, 69.5), false));
    }

    @Test void networkVariationLowersConfidenceAndEnforcementIsUnqualified() {
        var engine = new RiskEngine();
        var account = UUID.randomUUID();
        var clean = engine.observe(account, RiskEngine.Check.BLOCK_BREAK_RATE, 90, 80, 40, 20, 0, 0, DetectionMode.REVIEW);
        var noisy = engine.observe(account, RiskEngine.Check.BLOCK_BREAK_RATE, 90, 80, 40, 20, 35, 5_000, DetectionMode.REVIEW);
        assertTrue(clean.confidence() > noisy.confidence());
        assertEquals(2, noisy.violations());
        assertEquals(1, engine.queued(10).size());
        assertNull(engine.observe(account, RiskEngine.Check.BLOCK_BREAK_RATE, 90, 80, 40, 20, 0, 10_000, DetectionMode.DISABLED));
        assertThrows(IllegalArgumentException.class, () -> DetectionMode.parse("ENFORCE"));
    }

    private static PlayerObservations.Position position(long at, double y) {
        return new PlayerObservations.Position(at, 0, y, 0, 0, 0, false);
    }
}
