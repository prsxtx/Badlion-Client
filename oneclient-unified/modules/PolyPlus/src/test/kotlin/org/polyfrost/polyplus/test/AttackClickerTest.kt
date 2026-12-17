package org.polyfrost.polyplus.client.admin.clicking

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.Random

class AttackClickerTest {
    private fun settings() = AttackClicker.Options().apply { technique = "Constant"; cpsMin = 10; cpsMax = 10; maxPerTick = 1 }
    @Test fun `miss and item cooldown gates drop presses without later bursts`() {
        val clicker = AttackClicker(Random(1)); val options = settings()
        var progress = 0.5f; var queued = 0; var miss = 0
        clicker.reset(0, options)
        clicker.beginTick(0, options, false) { progress }
        assertEquals(0, clicker.click({ miss }) { queued++; true })
        progress = 1f; miss = 5
        clicker.beginTick(100, options, false) { progress }
        assertEquals(0, clicker.click({ miss }) { queued++; true })
        miss = 0
        clicker.beginTick(200, options, false) { progress }
        assertEquals(1, clicker.click({ miss }) { queued++; true })
        assertEquals(1, queued)
    }
    @Test fun `manual presses replace the next planned input`() {
        val clicker = AttackClicker(Random(2)); val options = settings()
        clicker.reset(0, options); clicker.beginTick(0, options, false) { 1f }
        assertEquals(1, clicker.click({ 0 }) { true })
        clicker.pressedByPlayer()
        clicker.beginTick(100, options, false) { 1f }
        assertEquals(0, clicker.click({ 0 }) { true })
    }
    @Test fun `cooldown boundary can enforce one click without clicking every following tick`() {
        val clicker = AttackClicker(Random(3)); val options = settings().apply { cpsMin = 1; cpsMax = 1 }
        clicker.reset(0, options)
        clicker.beginTick(0, options, true) { (it + 1) * 0.5f }
        assertEquals(0, clicker.click({ 0 }) { true })
        clicker.beginTick(50, options, true) { (it + 2) * 0.5f }
        assertEquals(1, clicker.click({ 0 }) { true })
        clicker.beginTick(100, options, true) { (it + 3) * 0.5f }
        assertEquals(0, clicker.click({ 0 }) { true })
    }
    @Test fun `zero minimum cooldown and disabled miss gating retain native queue limits`() {
        val clicker = AttackClicker(Random(4)); val options = settings().apply {
            minimumCooldownMin = 0f; minimumCooldownMax = 0f; missCooldown = false
        }
        clicker.reset(0, options); clicker.beginTick(0, options, false) { 0f }
        assertEquals(1, clicker.click({ 10 }) { true })
        assertEquals(0, clicker.click({ 10 }) { true })
        assertEquals(1, clicker.clickAmount)
    }
    @Test fun `all numeric bounds and non-finite cooldowns are validated`() {
        assertThrows(IllegalArgumentException::class.java) { settings().apply { cpsMin = 0 }.validate() }
        assertThrows(IllegalArgumentException::class.java) { settings().apply { cpsMin = 12; cpsMax = 11 }.validate() }
        assertThrows(IllegalArgumentException::class.java) { settings().apply { minimumCooldownMax = Float.NaN }.validate() }
        assertThrows(IllegalArgumentException::class.java) { settings().apply { maxPerTick = 6 }.validate() }
    }
}
