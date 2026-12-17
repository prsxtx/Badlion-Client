package org.polyfrost.polyplus.client.admin.aiming

import org.joml.Quaternionf
import org.joml.Vector2f
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.Random

class TargetMarkerTest {
    private val target=MarkerTarget(1,AimVector(3.0,4.0,5.0),1.8,3f,20f,1f,0,100)
    private fun mesh(o: TargetRenderingOptions)=TargetMarkerGeometry(Random(42)).world(o,target,.5f,500,1000,Quaternionf(),"polyplus:test")
    @Test fun `all original appearances keep their defaults and distinct option state`() {
        val o=TargetRenderingOptions();o.validate()
        assertEquals(8,TargetRenderingOptions.MODES.size);assertEquals("GlowingCircle",o.mode)
        assertEquals(0x644677FF,TargetRenderingOptions.argb(o.glowingCircle.outerColor))
        assertEquals(0xFF112233.toInt(),TargetRenderingOptions.argb("#112233"))
        o.circle.height.mode="Top";assertEquals("Feet",o.image.height.mode)
        o.circle.innerRadius=2f;assertThrows(IllegalArgumentException::class.java){o.validate()}
    }
    @Test fun `height modes use target health relative height and the original sine phase`() {
        val h=TargetRenderingOptions.Height();assertEquals(0.0,h.value(2.0,5f,20f,100,.5f))
        h.mode="Top";assertEquals(2.0,h.value(2.0,5f,20f,100,.5f))
        h.mode="Relative";assertEquals(1.0,h.value(2.0,5f,20f,100,.5f))
        h.mode="Health";assertEquals(.5,h.value(2.0,5f,20f,100,.5f))
        h.mode="Animated";assertNotEquals(h.value(2.0,5f,20f,100,.5f),h.value(2.0,5f,20f,100,.5f,true))
    }
    @Test fun `symmetric curve animation reverses at the exact period and deduplicates latest x`() {
        val a=TargetRenderingOptions.Animation();a.points=listOf(TargetRenderingOptions.CurvePoint(0f,0f),TargetRenderingOptions.CurvePoint(1f,180f))
        assertEquals(0f,a.value(0));assertEquals(180f,a.value(1000));assertEquals(90f,a.value(1500));assertEquals(0f,a.value(2000))
        a.symmetric=false;assertEquals(0f,a.value(1000))
        assertEquals(2f,CurveUtil.transform(listOf(Vector2f(0f,0f),Vector2f(0f,2f),Vector2f(1f,4f)),0f,.4f))
    }
    @Test fun `circle gradients retain both vertex colors and the chosen height`() {
        val o=TargetRenderingOptions();o.mode="Circle";o.circle.height.mode="Top";o.circle.innerRadius=.3f
        o.circle.innerColor="004677FF";val q=mesh(o)
        assertEquals(128,q.size);assertEquals(100,q[0].a.color ushr 24);assertEquals(0,q[0].c.color ushr 24)
        assertTrue(q.all {it.noDepth})
        assertEquals(5.8,q[0].a.pos.y,1E-6)
    }
    @Test fun `heart fill follows health and absorption with switchable depth and no layout drift`() {
        val o=TargetRenderingOptions();o.mode="Hearts";val geometry=TargetMarkerGeometry(Random(42))
        val first=geometry.world(o,target,0f,0,1000,Quaternionf(),null)
        assertTrue(first.isNotEmpty());assertTrue(first.all {it.noDepth})
        assertTrue(first.any {(it.a.color and 0xFFFFFF)==0xFFD648})
        val repeat=geometry.world(o,target,0f,0,1000,Quaternionf(),null);assertEquals(first,repeat)
        o.hearts.canBeCovered=true;val covered=geometry.world(o,target,0f,0,1000,Quaternionf(),null)
        assertTrue(covered.none {it.noDepth});assertEquals(first.size,covered.size)
        geometry.reset();val absent=geometry.world(o,target.copy(health=0f,absorption=0f),0f,0,1000,Quaternionf(),null)
        assertTrue(absent.isEmpty())
    }
    @Test fun `image uses independent scale and color while absent custom images draw nothing`() {
        val o=TargetRenderingOptions();o.mode="Image";o.image.scaleX=2f;o.image.scaleY=3f;o.image.color="80ABCDEF"
        val q=mesh(o).single();assertEquals("polyplus:test",q.texture)
        assertTrue(q.noDepth);assertEquals(0f,q.a.v);assertEquals(1f,q.b.v)
        assertEquals(2.0,q.d.pos.x-q.a.pos.x,1E-6);assertEquals(3.0,q.b.pos.y-q.a.pos.y,1E-6)
        assertEquals(0x80ABCDEF.toInt(),q.a.color)
        assertTrue(TargetMarkerGeometry().world(o,target,0f,0,1000,Quaternionf(),null).isEmpty())
    }
    @Test fun `ghost length and alpha decay are bounded and disabled rendering has no geometry`() {
        val o=TargetRenderingOptions();o.mode="Ghost";assertEquals(75,mesh(o).size)
        assertTrue(mesh(o).none {it.noDepth})
        assertEquals(255,mesh(o)[0].a.color ushr 24);assertEquals(0,mesh(o)[24].a.color ushr 24)
        o.enabled=false;assertTrue(mesh(o).isEmpty())
        o.ghost.size=Float.NaN;assertThrows(IllegalArgumentException::class.java){o.validate()}
    }
}
