package org.badlion.anticheat.paper;

import java.util.UUID;
import org.bukkit.util.BoundingBox;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.badlion.anticheat.paper.RiskEngine.Check.*;

class RiskEngineTest {
    @Test void deduplicatesAndRequiresIndependentSignalsForMedium() {
        var engine = new RiskEngine();
        var player = UUID.randomUUID();
        assertNull(engine.observe(player, MELEE_DISTANCE, Double.NaN, 6, 40, 20, 0));
        assertNull(engine.observe(player, MELEE_DISTANCE, 6, 6, 40, 20, 0));
        assertEquals(RiskEngine.Level.INFO, engine.observe(player, MELEE_DISTANCE, 7, 6, 40, 20, 0).level());
        assertNull(engine.observe(player, MELEE_DISTANCE, 8, 6, 40, 20, 1));
        assertEquals(RiskEngine.Level.LOW, engine.observe(player, MELEE_DISTANCE, 7, 6, 40, 20, 5_000).level());
        engine.observe(player, BLOCK_PLACEMENT_RATE, 41, 40, 40, 20, 5_001);
        assertEquals(RiskEngine.Level.INFO, engine.observe(player, BLOCK_BREAK_RATE, 85, 80, 40, 20, 5_002).level());
        assertEquals(RiskEngine.Level.MEDIUM, engine.observe(player, BLOCK_BREAK_RATE, 85, 80, 40, 20, 10_002).level());
        assertEquals(5, engine.recent(player, 10).size());
        engine.expire(80_000);
        assertTrue(engine.recent(player, 10).isEmpty());
    }

    @Test void capsReviewQueueAndMeasuresDistanceToTheBoxRatherThanItsCenter() {
        var engine = new RiskEngine();
        for (int index = 0; index < 600; index++) {
            engine.observe(UUID.randomUUID(), MELEE_DISTANCE, 7, 6, 40, 20, 0);
        }
        assertEquals(256, engine.recent(null, 600).size());
        var box = new BoundingBox(0, 0, 0, 1, 2, 1);
        assertEquals(0, DetectionListener.distance(1, 1, .5, box));
        assertEquals(5, DetectionListener.distance(4, 6, .5, box));
    }
}
