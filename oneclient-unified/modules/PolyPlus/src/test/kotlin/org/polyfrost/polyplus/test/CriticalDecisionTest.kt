package org.polyfrost.polyplus.client.admin.clicking

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class CriticalDecisionTest {
    private fun state() = CriticalDecision.State(true, false, false, false, -0.1, 0.42, 0.1,
        1f, 5f, 5f, 1.0, false, false)
    @Test fun `always requires a real falling critical but ignore accepts every state`() {
        val value = state()
        assertTrue(CriticalDecision.ready("Always", value) { _, _ -> null })
        for (rejected in listOf(value.copy(onGround = true), value.copy(fallDistance = 0.0), value.copy(cooldownProgress = 0.9f),
            value.copy(sprinting = true), value.copy(allowedIgnoringGround = false))) {
            assertFalse(CriticalDecision.ready("Always", rejected) { _, _ -> null })
            assertTrue(CriticalDecision.ready("Ignore", rejected) { _, _ -> null })
        }
        assertTrue(CriticalDecision.ready("Always", value.copy(sprinting = true, legacy = true)) { _, _ -> null })
    }
    @Test fun `smart waits during a viable jump and does not wait under a low ceiling`() {
        val value = state().copy(onGround = true, jumping = true, verticalMotion = 0.0, fallDistance = 0.0)
        assertTrue(CriticalDecision.waitForCrit(value) { _, motion -> assertEquals(0.42, motion, 0.0001); null })
        assertFalse(CriticalDecision.waitForCrit(value) { _, _ -> 1 })
        assertFalse(CriticalDecision.waitForCrit(value.copy(jumping = false)) { _, _ -> fail("Should not simulate a standing player") })
    }
    @Test fun `smart accounts for cooldown recovery before landing while falling`() {
        val value = state().copy(cooldownProgress = 0.5f, waitedCooldownTicks = 2f)
        assertTrue(CriticalDecision.waitForCrit(value) { _, _ -> 3 })
        assertFalse(CriticalDecision.waitForCrit(value) { _, _ -> 0 })
        assertFalse(CriticalDecision.waitForCrit(state()) { _, _ -> fail("An already possible critical must not simulate") })
    }
    @Test fun `sprint cancellation is limited to upcoming modern airborne attacks`() {
        assertTrue(CriticalDecision.stopSprint("Smart", false, false, true, true))
        assertTrue(CriticalDecision.stopSprint("Always", false, false, true, true))
        assertFalse(CriticalDecision.stopSprint("Ignore", false, false, true, true))
        assertFalse(CriticalDecision.stopSprint("Smart", true, false, true, true))
        assertFalse(CriticalDecision.stopSprint("Smart", false, true, true, true))
        assertFalse(CriticalDecision.stopSprint("Smart", false, false, false, true))
    }
}
