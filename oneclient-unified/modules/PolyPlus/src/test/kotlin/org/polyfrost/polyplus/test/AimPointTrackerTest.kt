package org.polyfrost.polyplus.client.admin.aiming

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.Random

class AimPointTrackerTest {
    private val eye = AimVector(0.0, 1.62, 0.0)
    private val box = AimBox(-0.3, 0.0, 3.0, 0.3, 1.8, 3.6)
    @Test fun `excluding a box part moves the selected aim point to an allowed part`() {
        val options = AimPointOptions().apply { exemptBoxParts = setOf("Head") }
        val point = AimPointTracker(Random(1)).find(eye, box, options)
        assertTrue(point.pos.y <= 1.2 + 1E-8)
        options.exemptBoxParts = setOf("Head", "Body", "Feet")
        val fallback = AimPointTracker(Random(1)).find(eye, box, options)
        assertTrue(fallback.pos.y > 1.2)
    }
    @Test fun `lazy holds small changes then updates after crossing its threshold`() {
        val tracker = AimPointTracker(Random(2)); val options = AimPointOptions().apply {
            lazy = true; thresholdMin = 0.2f; thresholdMax = 0.2f
        }
        val initial = tracker.find(eye, box, options)
        assertEquals(initial, tracker.find(eye, box.move(AimVector(0.0, 0.0, 0.05)), options))
        assertNotEquals(initial, tracker.find(eye, box.move(AimVector(0.0, 0.0, 0.5)), options))
    }
    @Test fun `delay retains the upstream previous point on its expiration tick`() {
        val tracker = AimPointTracker(Random(3)); val options = AimPointOptions().apply { delay = true; delayMin = 2; delayMax = 2 }
        val initial = tracker.find(eye, box, options)
        val moved = box.move(AimVector(0.0, 0.0, 0.5))
        assertEquals(initial, tracker.find(eye, moved, options))
        assertEquals(initial, tracker.find(eye, moved, options))
        assertNotEquals(initial, tracker.find(eye, moved, options))
    }
    @Test fun `gaussian defaults remain unchanged and configured offsets translate both point and box`() {
        val options = AimPointOptions().apply { gaussian = true }
        val tracker = AimPointTracker(Random(4)); val first = tracker.find(eye, box, options)
        repeat(10) { assertEquals(first, tracker.find(eye, box, options)) }
        options.yawOffsetMin = 1f; options.yawOffsetMax = 1f; options.pitchOffsetMin = 1f; options.pitchOffsetMax = 1f
        repeat(20) { tracker.find(eye, box, options) }
        val changed = tracker.find(eye, box, options)
        assertNotEquals(first, changed)
        assertEquals(changed.pos, changed.box.nearest(changed.pos))
        tracker.reset(); assertEquals(first, tracker.find(eye, box, AimPointOptions()))
    }
    @Test fun `invalid nested ranges and non-finite values cannot enter the tracker`() {
        assertThrows(IllegalArgumentException::class.java) { AimPointOptions().apply { speedMin = Float.NaN }.validate() }
        assertThrows(IllegalArgumentException::class.java) { AimPointOptions().apply { thresholdMax = 0f }.validate() }
        assertThrows(IllegalArgumentException::class.java) { AimPointOptions().apply { exemptBoxParts = setOf("Other") }.validate() }
        assertThrows(IllegalArgumentException::class.java) { AimPointOptions().apply { delayMax = 6 }.validate() }
    }
}
