package org.polyfrost.polyplus.client.admin.aiming

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import kotlin.math.abs

class AimGeometryTest {
    private val box = AimBox(-0.3, 0.0, 3.0, 0.3, 1.8, 3.6)
    @Test fun `perspective points stay on the surface and respect the point budget`() {
        for (eye in listOf(AimVector(0.0, 1.62, 0.0), AimVector(2.0, 4.0, 5.0), AimVector(-1.0, -2.0, 3.4))) {
            val points = projectAimPoints(eye, box)
            assertTrue(points.isNotEmpty() && points.size <= 128)
            for (point in points) {
                assertTrue(point.distanceToSqr(box.nearest(point)) < 1E-24)
                assertTrue(listOf(abs(point.x - box.minX), abs(point.x - box.maxX), abs(point.y - box.minY),
                    abs(point.y - box.maxY), abs(point.z - box.minZ), abs(point.z - box.maxZ)).min() < 1E-7)
            }
        }
        assertTrue(projectAimPoints(box.center, box).isEmpty())
    }
    @Test fun `surface grid handles extreme aspect ratios and zero width without exceeding budget`() {
        for ((a, b) in listOf(1.0 to 1.0, 1E9 to 1E-5, 1E-5 to 1E9, 0.0 to 1.0, 0.0 to 0.0)) {
            val (x, y) = fairAimPointCounts(a, b, 128)
            assertTrue(x >= 1 && y >= 1 && x * y <= 128)
        }
        assertThrows(IllegalArgumentException::class.java) { fairAimPointCounts(1.0, 1.0, 0) }
    }
    @Test fun `fov uses the bounding silhouette and recognizes an edge hit instead of testing the centre`() {
        val eye = AimVector(0.0, 1.79, 0.0)
        val view = (AimVector(0.29, 1.79, 3.0) - eye).normalized()
        assertEquals(1.0, maxCosToBox(eye, view, box), 1E-10)
        val away = AimVector(1.0, 0.0, 0.0)
        val exact = maxCosToBox(eye, away, box)
        assertTrue(exact in -1.0..1.0)
        for (point in projectAimPoints(eye, box, 2048))
            assertTrue(exact + 1E-9 >= (point - eye).normalized().dot(away))
    }
    @Test fun `yaw pitch round trip preserves arbitrary look directions`() {
        val eye = AimVector(3.0, 2.0, -5.0)
        for (point in listOf(AimVector(-2.0, 6.0, 4.0), AimVector(4.0, -3.0, -7.0), AimVector(3.0, 10.0, -5.0))) {
            val expected = (point - eye).normalized()
            assertTrue(expected.distanceToSqr(AimRotation.lookingAt(point, eye).direction()) < 1E-12)
        }
    }
}
