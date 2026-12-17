package org.polyfrost.polyplus.client.admin.clicking

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class CrosshairAttackPlanTest {
    @Test fun `wait does not cancel an item use and applies the configured post-use delay`() {
        val plan = CrosshairAttackPlan(); var stopped = 0
        fun at(tick: Long, using: Boolean) = plan.canAttack(tick, true, true, using, "Wait", 2) { stopped++ }
        assertFalse(at(0, true)); assertFalse(at(1, true)); assertFalse(at(2, false))
        assertFalse(at(3, false)); assertFalse(at(4, false)); assertTrue(at(5, false))
        assertEquals(0, stopped)
    }
    @Test fun `stop emits one release then waits without releasing repeatedly`() {
        val plan = CrosshairAttackPlan(); var stopped = 0
        fun at(tick: Long, using: Boolean) = plan.canAttack(tick, true, true, using, "Stop", 2) { stopped++ }
        assertFalse(at(0, true)); assertFalse(at(1, true)); assertFalse(at(2, true))
        assertTrue(at(3, false)); assertEquals(1, stopped)
    }
    @Test fun `ignore can attack while using and critical rejection never cancels item use`() {
        val plan = CrosshairAttackPlan(); var stopped = 0
        assertTrue(plan.canAttack(0, true, true, true, "Ignore", 0) { stopped++ })
        assertFalse(plan.canAttack(1, true, false, true, "Stop", 0) { stopped++ })
        assertFalse(plan.canAttack(2, false, true, true, "Stop", 0) { stopped++ })
        assertEquals(0, stopped)
    }
    @Test fun `reset cancels a suspended wait from an old world or disabled module`() {
        val plan = CrosshairAttackPlan()
        assertFalse(plan.canAttack(0, true, true, true, "Wait", 20) {})
        plan.reset()
        assertTrue(plan.canAttack(1, true, true, false, "Wait", 20) {})
    }
}
