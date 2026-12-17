package org.polyfrost.polyplus.client.admin.backtrack

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.polyfrost.polyplus.client.admin.aiming.AimVector
import org.polyfrost.polyplus.client.admin.aiming.MarkerQuad

class BacktrackWireframeTest {
    private val camera=AimVector(3.0,2.0,4.0)
    private fun points(quads: List<MarkerQuad>)=quads.flatMap {listOf(it.a.pos,it.b.pos,it.c.pos,it.d.pos)}
    @Test fun `standing wireframe has the original six boxes scale and optional outlines`() {
        val pose=BacktrackWireframe.Pose(AimVector.ZERO,0f,0f)
        val filled=BacktrackWireframe.world(pose,camera,0x57242093,0)
        assertEquals(36,filled.size);assertEquals(1.9,points(filled).maxOf {it.y},1E-6)
        val all=BacktrackWireframe.world(pose,camera,0x57242093,0xFF242093.toInt())
        assertEquals(108,all.size);assertTrue(all.all {it.noDepth})
        assertTrue(BacktrackWireframe.world(pose,camera,0,0).isEmpty())
    }
    @Test fun `crouching and swimming reproduce distinct body and head transforms`() {
        fun shape(type: String)=points(BacktrackWireframe.world(BacktrackWireframe.Pose(AimVector.ZERO,0f,0f,type),camera,-1,0))
        val standing=shape("Standing");val crouching=shape("Crouching");val swimming=shape("Swimming")
        assertTrue(crouching.maxOf {it.y}<standing.maxOf {it.y})
        assertTrue(swimming.maxOf {it.z}-swimming.minOf {it.z}>1.5)
        assertTrue(swimming.maxOf {it.y}-swimming.minOf {it.y}<standing.maxOf {it.y})
        assertNotEquals(crouching,swimming)
    }
    @Test fun `local transforms preserve small limbs near the world border and rotate the silhouette`() {
        val origin=AimVector(29_999_900.0,64.0,-29_999_900.0)
        val pose=BacktrackWireframe.Pose(origin,90f,15f)
        val mesh=BacktrackWireframe.world(pose,origin+camera,-1,0)
        assertEquals(36,mesh.size)
        assertTrue(points(mesh).all {(it-origin).length()<3})
        val first=mesh.first();assertTrue((first.b.pos-first.a.pos).length() in .2..1.0)
    }
}
