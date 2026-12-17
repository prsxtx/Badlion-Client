package org.polyfrost.polyplus.client.admin.combat

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ServerAttackClockTest {
    @Test fun `cooldown follows real server time instead of accelerated client ticks`() {
        var now = 1L; val clock = ServerAttackClock { now }
        now += 250_000_000
        assertEquals(1.1f, clock.progress(5f), 0.0001f)
        clock.resetAttack(); assertEquals(0.1f, clock.progress(5f), 0.0001f)
        assertEquals(0.5f, clock.progress(5f, 2), 0.0001f)
    }
    @Test fun `time update measurements use fifteen intervals and honor server lag`() {
        var now = 1L; val clock = ServerAttackClock { now }; clock.timeUpdate()
        repeat(20) { now += 2_000_000_000; clock.timeUpdate() }
        assertEquals(10.0, clock.serverTps, 0.0001)
        clock.resetAttack(); now += 500_000_000
        assertEquals(5, clock.ticks()); assertEquals(0.55f, clock.progress(10f), 0.0001f)
        clock.reset(); assertTrue(clock.serverTps.isNaN()); assertEquals(1.0, clock.tickSpeed(20f))
    }
}
