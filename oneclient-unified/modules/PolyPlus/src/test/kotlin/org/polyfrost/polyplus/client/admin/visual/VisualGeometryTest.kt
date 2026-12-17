package org.polyfrost.polyplus.client.admin.visual

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.joml.Matrix4f
import org.polyfrost.polyplus.client.admin.aiming.*

class VisualGeometryTest {
    @Test fun mergesTransitiveBoxesWithoutMergingDifferentColors() {
        fun b(x: Double,c: Int)=VisualGeometry.Box(AimBox(x,0.0,0.0,x+1,1.0,1.0),c)
        val merged=VisualGeometry.merge(listOf(b(0.0,1),b(1.8,1),b(.9,1),b(.5,2)))
        assertEquals(2,merged.size);assertEquals(2.8,merged.first {it.color==1}.bounds.maxX,.00001)
    }
    @Test fun projectsFrontBoxAndRejectsBoxBehindCamera() {
        val projection=Matrix4f().perspective(Math.toRadians(90.0).toFloat(),1f,.05f,100f)
        val front=VisualGeometry.project(AimBox(-.5,-.5,-3.0,.5,.5,-2.0),AimVector.ZERO,projection,100,100)!!
        assertTrue(front[0]<50&&front[2]>50&&front[1]<50&&front[3]>50)
        assertNull(VisualGeometry.project(AimBox(-.5,-.5,2.0,.5,.5,3.0),AimVector.ZERO,projection,100,100))
    }
    @Test fun crossingCameraPlaneProducesFiniteClippedCoordinates() {
        val projection=Matrix4f().perspective(Math.toRadians(90.0).toFloat(),1f,.05f,100f)
        val rect=VisualGeometry.project(AimBox(-1.0,-1.0,-2.0,1.0,1.0,1.0),AimVector.ZERO,projection,800,600)!!
        assertTrue(rect.all {it.isFinite()});assertTrue(rect[0]<rect[2]&&rect[1]<rect[3])
    }
    @Test fun imageMappingKeepsAspectAndCentersCover() {
        val settings=ChamsSettings();assertArrayEquals(floatArrayOf(256f,128f,0f,0f),settings.imageMapping(800,600,200,100))
        settings.mapping="Cover";assertArrayEquals(floatArrayOf(1200f,600f,-200f,0f),settings.imageMapping(800,600,200,100))
        settings.mapping="Stretch";assertArrayEquals(floatArrayOf(800f,600f,0f,0f),settings.imageMapping(800,600,200,100))
    }
    @Test fun screenCornerAndHealthOptionsProduceFiniteRectangles() {
        val options=EspSettings();options.corner=true
        val boxes=VisualGeometry.screen(VisualGeometry.Box(AimBox(0.0,0.0,0.0,1.0,2.0,1.0),-1,5f,20f),floatArrayOf(10f,20f,50f,100f),options,2f)
        assertTrue(boxes.size>16);assertTrue(boxes.all {it.x1.isFinite()&&it.x2>it.x1&&it.y2>it.y1})
        options.outline=false;options.fill=false;options.healthBar=false
        assertTrue(VisualGeometry.screen(VisualGeometry.Box(AimBox(0.0,0.0,0.0,1.0,2.0,1.0),-1),floatArrayOf(10f,20f,50f,100f),options,2f).isEmpty())
    }
    @Test fun allGlowStyleDefaultsRetainEightParameterContract() {
        val glow=GlowSettings();glow.validate()
        for(style in GlowSettings.STYLES){glow.style=style;val value=glow.values();assertEquals(8,value.params(style).size);assertTrue(value.range(style) in 1f..64f)}
        glow.neon.bloomRadius=33f;assertThrows(IllegalArgumentException::class.java){glow.validate()}
    }
    @Test fun defaultsValidateAndMalformedRangeOrHueFails() {
        EspSettings().validate();ChamsSettings().validate()
        val esp=EspSettings();assertEquals(60f,esp.hue(50f));assertEquals(120f,esp.hue(400f))
        esp.distanceHue=listOf(EspSettings.HuePoint(50f,0f),EspSettings.HuePoint(10f,120f))
        assertThrows(IllegalArgumentException::class.java){esp.validate()}
        val chams=ChamsSettings();chams.tileWidth=0;assertThrows(IllegalArgumentException::class.java){chams.validate()}
    }
}
