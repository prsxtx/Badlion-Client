package org.polyfrost.polyplus.client.admin.aiming

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.random.Random

class AngleSmoothingTest {
    @Test fun `linear uses the wrapped control delta and independent per-axis factors`() {
        val options = AngleSmoothing.Options().apply {
            mode = "Linear"; linearHorizontalMin = 10f; linearHorizontalMax = 10f
            linearVerticalMin = 20f; linearVerticalMax = 20f
        }
        val actual = AngleSmoothing(Random(1)).process(options, AimRotation(170f, 0f), AimRotation(-170f, 15f))
        assertEquals(178f, actual.yaw, 0.00001f)
        assertEquals(12f, actual.pitch, 0.00001f)
    }
    @Test fun `sigmoid applies its configured midpoint and steepness before the linear step`() {
        val options = AngleSmoothing.Options().apply { mode = "Sigmoid" }
        val start = AimRotation(0f, 0f); val target = AimRotation(60f, 40f)
        val distance = sqrt(5200f)
        val factor = ((1 / (1 + exp((-10f * (distance / 120f - 0.3f)).toDouble()))) * 180).toFloat()
        assertEquals(start.towards(target, factor, factor), AngleSmoothing(Random(1)).process(options, start, target))
    }
    @Test fun `every mode converges across the yaw wrap without overshooting`() {
        for (mode in listOf("Linear", "Sigmoid", "Interpolation")) {
            val options = AngleSmoothing.Options().apply { this.mode = mode }
            val smoothing = AngleSmoothing(Random(7)); val target = AimRotation(-179f, -55f)
            var current = AimRotation(179f, 60f)
            repeat(300) {
                val previous = current.distanceTo(target)
                current = smoothing.process(options, current, target)
                assertTrue(current.yaw.isFinite() && current.pitch.isFinite())
                assertTrue(current.distanceTo(target) <= previous + 0.0001f)
            }
            assertTrue(current.distanceTo(target) < 0.001f, "$mode did not reach target: $current")
            assertEquals(current, smoothing.process(options, current, current))
        }
    }
    @Test fun `invalid modes and non-finite speeds are rejected`() {
        assertThrows(IllegalArgumentException::class.java) { AngleSmoothing.Options().apply { mode = "Other" }.validate() }
        assertThrows(IllegalArgumentException::class.java) { AngleSmoothing.Options().apply { sigmoidSteepness = Float.NaN }.validate() }
        assertThrows(IllegalArgumentException::class.java) { AngleSmoothing.Options().apply { horizontalPercentMax = 0 }.validate() }
    }
}
