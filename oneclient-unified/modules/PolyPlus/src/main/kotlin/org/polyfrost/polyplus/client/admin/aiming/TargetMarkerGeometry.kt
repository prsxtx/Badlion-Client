/* TargetRenderer geometry and heart animation from LiquidBounce 0.43.0.
 * Copyright (c) 2015 - 2026 CCBlueX. SPDX-License-Identifier: GPL-3.0-or-later.
 * The heart shader's analytic boundary is tessellated for the shared legacy/modern renderer.
 */
package org.polyfrost.polyplus.client.admin.aiming

import org.joml.Matrix4f
import org.joml.Quaternionf
import org.joml.Vector3f
import java.util.Random
import kotlin.math.*

data class MarkerVertex(val pos: AimVector, val color: Int, val u: Float = 0f, val v: Float = 0f)
data class MarkerQuad(val a: MarkerVertex, val b: MarkerVertex, val c: MarkerVertex, val d: MarkerVertex,
    val texture: String = "adin:textures/wardrobe/white.png", val noDepth: Boolean = true)
data class MarkerTarget(val id: Int, val pos: AimVector, val height: Double, val health: Float, val maxHealth: Float,
    val absorption: Float, val hurt: Int, val age: Int)

class TargetMarkerGeometry(private val random: Random = Random()) {
    private data class Placement(val angle: Float, val height: Float)
    private val placements = ArrayList<Placement>()
    private var targetId = -1; private var size = 0f; private var flash = 0f; private var squeeze = 0f; private var updated = 0L
    fun reset() { placements.clear(); targetId = -1; flash = 0f; squeeze = 0f; updated = 0 }
    fun world(o: TargetRenderingOptions, target: MarkerTarget, partial: Float, elapsed: Long, now: Long,
              camera: Quaternionf, image: String?): List<MarkerQuad> {
        if (!o.enabled) return emptyList()
        val quads = ArrayList<MarkerQuad>()
        fun point(x: Double,y: Double,z: Double) = target.pos + AimVector(x,y,z)
        fun height(h: TargetRenderingOptions.Height,glow: Boolean = false) = h.value(target.height,target.health,target.maxHealth,target.age,partial,glow)
        fun quad(a: AimVector,b: AimVector,c: AimVector,d: AimVector,color: Int) {
            quads += MarkerQuad(MarkerVertex(a,color),MarkerVertex(b,color),MarkerVertex(c,color),MarkerVertex(d,color))
        }
        fun ring(radius: Float, inner: Float, outerColor: Int, innerColor: Int, y: Double, dy: Double = 0.0) {
            repeat(64) { index ->
                val a = index*PI/32; val b = (index+1)*PI/32
                quads += MarkerQuad(MarkerVertex(point(cos(a)*radius,y,sin(a)*radius),outerColor),
                    MarkerVertex(point(cos(b)*radius,y,sin(b)*radius),outerColor),
                    MarkerVertex(point(cos(b)*inner,y+dy,sin(b)*inner),innerColor),
                    MarkerVertex(point(cos(a)*inner,y+dy,sin(a)*inner),innerColor))
            }
        }
        fun outline(radius: Float,color: Int,y: Double) = ring(radius+.004f,max(0f,radius-.004f),color,color,y)
        when(o.mode) {
            "Legacy" -> with(o.legacy) {
                val c=TargetRenderingOptions.argb(color); val lo=target.height+extraYOffset; val hi=lo+height
                val p=listOf(point(-size.toDouble(),lo,-size.toDouble()),point(size.toDouble(),lo,-size.toDouble()),
                    point(size.toDouble(),lo,size.toDouble()),point(-size.toDouble(),lo,size.toDouble()))
                val t=p.map { it+AimVector(0.0,(hi-lo),0.0) }
                quad(p[0],p[1],p[2],p[3],c); quad(t[3],t[2],t[1],t[0],c)
                repeat(4) { i -> val j=(i+1)%4; quad(p[i],t[i],t[j],p[j],c) }
            }
            "Circle" -> with(o.circle) {
                val y=height(height); ring(radius,innerRadius,TargetRenderingOptions.argb(outerColor),TargetRenderingOptions.argb(innerColor),y)
                outline(radius,TargetRenderingOptions.argb(outlineColor),y)
            }
            "GlowingCircle" -> with(o.glowingCircle) {
                val y=height(height); val c=TargetRenderingOptions.argb(outerColor)
                ring(radius,radius,c,TargetRenderingOptions.argb(glowColor),y,if(height.mode=="Animated") height(height,true)-y else glowHeight.toDouble())
                ring(radius,0f,c,c,y); outline(radius,TargetRenderingOptions.argb(outlineColor),y)
            }
            "Image" -> if(image!=null) with(o.image) {
                val rotation=Quaternionf(camera).rotateLocalZ(Math.toRadians(rotate.value(elapsed).toDouble()).toFloat())
                quads += billboard(point(0.0,height(height),0.0),scaleX.toDouble(),scaleY.toDouble(),rotation,TargetRenderingOptions.argb(color),image,flipV=true)
            }
            "Ghost" -> with(o.ghost) {
                val color=TargetRenderingOptions.argb(color); val distance=10.0+length*.2
                for(path in 0..2) for(i in 0 until length) {
                    val a=.15f*(elapsed-i*distance)/30; val s=sin(a)*.67; val c=cos(a)*.67
                    val offset=when(path) {0->AimVector(s,c,-c);1->AimVector(-s,s,-c);else->AimVector(-s,-s,c)}
                    // Keep the original pivot translation around the billboard centre.
                    val before=AimVector(-size/2.0,-size/2.0,0.0)
                    val after=Vector3f(size/2,size/2,0f).rotate(camera)
                    val pivot=before+AimVector(after.x.toDouble(),after.y.toDouble(),after.z.toDouble())
                    val alpha=max(0,(color ushr 24)-i*15)
                    quads += billboard(point(.2,1.25,0.0)+offset+pivot,size.toDouble(),size.toDouble(),camera,
                        (color and 0xFFFFFF) or (alpha shl 24),"polyplus:textures/admin/glow.png",centerLeft=true,noDepth=false)
                }
            }
            "Hearts" -> hearts(o.hearts,target,now,quads)
        }
        return quads
    }
    private fun hearts(o: TargetRenderingOptions.Hearts,t: MarkerTarget,now: Long,out: MutableList<MarkerQuad>) {
        data class Slot(val color: Int,val fill: Float)
        val base=TargetRenderingOptions.argb(o.color); val slots=ArrayList<Slot>()
        fun add(amount: Float,color: Int) {
            val count=(amount.coerceAtLeast(0f)/2).coerceAtMost(2048f); repeat(count.toInt()) { slots+=Slot(color,1f) }
            if(count%1>0)slots+=Slot(color,count%1)
        }
        if(o.dynamicCount)add(t.health,base) else repeat(o.heartCount) {slots+=Slot(base,1f)}
        add(t.absorption,(base and 0xFF000000.toInt()) or 0xFFD648)
        var dt=if(updated!=0L)((now-updated)/1000f).coerceIn(0f,.25f) else 0f; updated=now
        if(t.id!=targetId||o.size!=size) {targetId=t.id;size=o.size;placements.clear();flash=0f;squeeze=0f;dt=0f}
        flash=if(t.hurt in 8..10)1f else max(0f,flash-dt*3.5f)
        squeeze+=when(t.hurt) {
            in (5+o.squeezeSpeed)..10 -> max(0f,dt*o.squeezeStrength*5)
            in (1+o.squeezeSpeed)..(4+o.squeezeSpeed) -> -min(squeeze,dt*o.squeezeStrength*5)
            else -> -squeeze
        }
        var attempts=0; val limit=max(64,slots.size*24)
        while(placements.size<slots.size) {
            val next=Placement(random.nextFloat()*360,random.nextFloat())
            if(attempts++<limit && placements.any {
                val a=abs(it.angle-next.angle); min(a,360-a)<o.size*115 && abs(it.height-next.height)<o.size*2
            })continue
            placements+=next
        }
        for((index,slot)in slots.withIndex()) {
            val p=placements[index]; val angle=Math.toRadians(p.angle+now/1000.0*o.orbitSpeed)
            val radius=(o.orbitRadius-squeeze).coerceIn(.05f,o.orbitRadius)
            val pos=t.pos+AimVector(cos(angle)*radius,o.yOffset+t.height*p.height,sin(angle)*radius)
            val to=t.pos-pos; val rotation=Quaternionf().rotateY(atan2(to.x,to.z).toFloat())
            val color=mix(slot.color,(slot.color and 0xFF000000.toInt()) or 0xFF0000,flash)
            heart(out,pos,rotation,o.size,color.let {(it and 0xFFFFFF) or ((it ushr 24)/4 shl 24)},1f,!o.canBeCovered)
            heart(out,pos,rotation,o.size,color,slot.fill,!o.canBeCovered)
        }
    }
    companion object {
        fun mix(a: Int,b: Int,t: Float): Int {
            var out=0; for(shift in intArrayOf(0,8,16,24))out=out or (((a ushr shift and 255)+((b ushr shift and 255)-(a ushr shift and 255))*t).toInt().coerceIn(0,255) shl shift)
            return out
        }
        private fun billboard(center: AimVector,width: Double,height: Double,rotation: Quaternionf,color: Int,texture: String,centerLeft: Boolean=false,noDepth: Boolean=true,flipV: Boolean=false): MarkerQuad {
            fun v(x: Double,y: Double,u: Float,v: Float): MarkerVertex {
                val p=Vector3f(x.toFloat(),y.toFloat(),0f).rotate(rotation)
                return MarkerVertex(center+AimVector(p.x.toDouble(),p.y.toDouble(),p.z.toDouble()),color,u,v)
            }
            val left=if(centerLeft)0.0 else -width/2; val right=left+width
            val bottom=if(flipV)0f else 1f;val top=1f-bottom
            return MarkerQuad(v(left,-height/2,0f,bottom),v(left,height/2,0f,top),v(right,height/2,1f,top),v(right,-height/2,1f,bottom),texture,noDepth)
        }
        private val heartBoundary: List<Pair<Double,Double>> = buildList {
            add(0.0 to 0.0)
            for(i in 0..48) { val a=Math.toRadians(-45.0+i*180.0/48); add((.25+cos(a)*sqrt(2.0)/4) to (.75+sin(a)*sqrt(2.0)/4)) }
            for(i in 0..48) { val a=Math.toRadians(135.0-i*180.0/48); add(-(.25+cos(a)*sqrt(2.0)/4) to (.75+sin(a)*sqrt(2.0)/4)) }
        }.map { (x,y) -> (x/(.6035534*1.02)*1.0938363) to ((y-.5517767)/(.5517767*1.02)) }
        private fun heart(out: MutableList<MarkerQuad>,pos: AimVector,rotation: Quaternionf,size: Float,color: Int,fill: Float,noDepth: Boolean) {
            if(fill<=0 || color ushr 24==0)return
            val right=-1.0938363+2*1.0938363*fill
            for(i in heartBoundary.indices) {
                val input=listOf(0.0 to 0.0,heartBoundary[i],heartBoundary[(i+1)%heartBoundary.size]); val clipped=ArrayList<Pair<Double,Double>>()
                for(j in input.indices) {
                    val a=input[j]; val b=input[(j+1)%input.size]; val inside=a.first<=right; val nextInside=b.first<=right
                    if(inside)clipped+=a
                    if(inside!=nextInside) {val t=(right-a.first)/(b.first-a.first);clipped+=right to (a.second+(b.second-a.second)*t)}
                }
                if(clipped.size<3)continue
                fun v(p: Pair<Double,Double>): MarkerVertex {val q=Vector3f((p.first*size).toFloat(),(p.second*size).toFloat(),0f).rotate(rotation)
                    return MarkerVertex(pos+AimVector(q.x.toDouble(),q.y.toDouble(),q.z.toDouble()),color)}
                out+=MarkerQuad(v(clipped[0]),v(clipped[1]),v(clipped[2]),v(clipped.getOrElse(3){clipped[2]}),noDepth=noDepth)
            }
        }
    }
}
