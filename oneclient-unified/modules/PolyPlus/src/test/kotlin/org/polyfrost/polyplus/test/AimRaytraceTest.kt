package org.polyfrost.polyplus.client.admin.aiming

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class AimRaytraceTest {
    private val eye = AimVector(0.0, 1.62, 0.0)
    private val box = AimBox(-0.3, 0.0, 3.0, 0.3, 1.8, 3.6)
    @Test fun `preferred visible spot takes the fast path and range bounds are strict`() {
        val preferred = AimVector(0.0, 1.5, 3.1)
        var casts = 0
        val actual = raytraceAimBox(eye, box, 4.2, 0.0, preferred) { _, _ -> casts++; true }
        assertNotNull(actual); assertEquals(1, casts)
        assertEquals(3.0, actual!!.point.z, 1E-10)
        assertNull(raytraceAimBox(AimVector(0.0, 1.0, 0.0), box, 3.0, 0.0, AimVector(0.0, 1.0, 3.0)) { _, _ -> true })
    }
    @Test fun `wall range controls hidden points and visible fallback beats an invisible candidate`() {
        assertNull(raytraceAimBox(eye, box, 4.2, 0.0, box.center) { _, _ -> false })
        assertNotNull(raytraceAimBox(eye, box, 4.2, 4.0, box.center) { _, _ -> false })
        val actual = raytraceAimBox(eye, box, 4.2, 0.0, box.center) { _, point -> point.y > 1.6 }
        assertNotNull(actual); assertTrue(actual!!.point.y > 1.6)
    }
    @Test fun `an eye inside a hitbox can select a surface instead of aiming at itself`() {
        val inside = box.center
        val actual = raytraceAimBox(inside, box, 4.2, 0.0, inside) { _, _ -> true }
        assertNotNull(actual); assertTrue(actual!!.point.distanceToSqr(inside) > 0)
        assertTrue(actual.rotation.yaw.isFinite() && actual.rotation.pitch.isFinite())
    }
}
