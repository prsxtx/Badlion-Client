package org.polyfrost.polyplus.client.admin.aiming

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class AimbotEngineTest {
    private val eyes = AimVector(0.0, 1.62, 0.0)
    private fun target(x: Double) = AimbotEngine.Target(x, AimBox(x - 0.3, 0.0, 3.0, x + 0.3, 1.8, 3.6))
    @Test fun `target selection skips unreachable boxes and honors the caller's ordered candidates`() {
        val options = AimbotSettings(); val engine = AimbotEngine()
        val reachable = target(1.0)
        engine.tick(options, AimRotation(0f, 0f), eyes, listOf(target(100.0), reachable), true) { _, _ -> true }
        assertEquals(reachable, engine.selected)
        assertTrue(engine.render(options, 1f, 1f, false, false)!!.yaw < 0)
    }
    @Test fun `failed requirements clear a prior target and pending interpolation`() {
        val options = AimbotSettings(); val engine = AimbotEngine()
        engine.tick(options, AimRotation(0f, 0f), eyes, listOf(target(1.0)), true) { _, _ -> true }
        engine.tick(options, AimRotation(0f, 0f), eyes, listOf(target(1.0)), false) { _, _ -> true }
        assertNull(engine.selected); assertNull(engine.render(options, 1f, 1f, false, false))
    }
    @Test fun `lazy rotation preserves an existing hit and axis filters preserve their initial angles`() {
        val options = AimbotSettings().apply { lazyRotation = true; axis = setOf("Horizontal") }
        val engine = AimbotEngine(); val rotation = AimRotation(0f, 0f)
        engine.tick(options, rotation, eyes, listOf(target(0.0)), true) { _, _ -> true }
        assertEquals(rotation, engine.render(options, 1f, 1f, false, false))
        engine.tick(options, rotation, eyes, listOf(target(1.0)), true) { _, _ -> true }
        assertEquals(0f, engine.render(options, 1f, 1f, false, false)!!.pitch)
    }
    @Test fun `manual mouse turn updates both interpolation endpoints and screens obey ignore settings`() {
        val options = AimbotSettings(); val engine = AimbotEngine()
        engine.tick(options, AimRotation(0f, 0f), eyes, listOf(target(1.0)), true) { _, _ -> true }
        val before = engine.render(options, 0.5f, 1f, false, false)!!
        engine.mouseTurn(20.0, 10.0)
        val after = engine.render(options, 0.5f, 1f, false, false)!!
        assertEquals(before.yaw + 3f, after.yaw, 0.0001f); assertEquals(before.pitch + 1.5f, after.pitch, 0.0001f)
        assertNull(engine.render(options, 1f, 1f, true, false))
        options.ignore = setOf("Screen"); assertNotNull(engine.render(options, 1f, 1f, true, false))
        assertNull(engine.render(options, 1f, 1f, true, true))
    }
    @Test fun `all nested option ranges and selections are checked before use`() {
        assertThrows(IllegalArgumentException::class.java) { AimbotSettings().apply { wallRange = 8f }.validate() }
        assertThrows(IllegalArgumentException::class.java) { AimbotSettings().apply { target.priorities = listOf("Type", "Type") }.validate() }
        assertThrows(IllegalArgumentException::class.java) { AimbotSettings().apply { requires = setOf("Other") }.validate() }
        assertThrows(IllegalArgumentException::class.java) { AimbotSettings().apply { angleSmooth.mode = "Other" }.validate() }
    }
}
