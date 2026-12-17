package org.badlion.anticheat.paper;

import org.badlion.anticheat.paper.ObservationGeometry.Box;
import org.badlion.anticheat.paper.ObservationGeometry.Point;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ObservationGeometryTest {
    @Test void usesTheNearestSupportFaceIncludingItsEdges() {
        var block = new Box(0, 0, 0, 1, 1, 1);
        assertEquals(0, block.distance(new Point(1, 1, 1)));
        assertEquals(2, block.distance(new Point(3, .5, .5)));
        assertEquals(Math.sqrt(2), block.distance(new Point(2, 2, .5)));
    }

    @Test void allowsAimingAnywhereInsideTheExpandedTargetSilhouette() {
        var target = new Box(4, 0, -.3, 4.6, 1.8, .3);
        var eye = new Point(0, 1.62, 0);
        assertEquals(0, target.angularMiss(eye, new Point(4.5, 0, .3), .25));
        assertEquals(0, target.angularMiss(new Point(4.2, 1.5, 0), new Point(0, 0, 1), .25));
        assertTrue(target.angularMiss(eye, new Point(0, 0, 1), .25) > 60);
        assertTrue(Double.isNaN(target.angularMiss(eye, new Point(0, 0, 0), .25)));
    }
}
