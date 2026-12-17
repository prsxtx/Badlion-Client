package org.badlion.anticheat.paper;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ContainerMovementTest {
    @Test void onlyReturnsGroundTravelFromARecentEstablishedWindow() {
        var motion = new ContainerMovement();
        motion.sample(0, .9);
        assertEquals(0, motion.distanceAtClick(0));
        motion.opened(10);
        for (int time = 110; time <= 510; time += 80) motion.sample(time, .5);
        assertEquals(0, motion.distanceAtClick(430));
        assertEquals(3.0, motion.distanceAtClick(510));
        assertEquals(0, motion.distanceAtClick(680));
        motion.closed();
        assertEquals(0, motion.distanceAtClick(690));
    }

    @Test void discardsDiscontinuitiesAndMovementFromBeforeContextReset() {
        var motion = new ContainerMovement();
        motion.opened(10);
        for (int time = 200; time <= 600; time += 80) motion.sample(time, .1);
        assertEquals(.6, motion.distanceAtClick(600), .00001);
        motion.sample(620, 14);
        assertEquals(0, motion.distanceAtClick(625));
        motion.sample(630, .7);
        motion.resetMotion();
        assertEquals(0, motion.distanceAtClick(950));
    }
}
