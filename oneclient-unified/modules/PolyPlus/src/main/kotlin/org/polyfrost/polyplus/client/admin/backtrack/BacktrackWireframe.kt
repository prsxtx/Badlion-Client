/* WireframePlayer and BlinkEspBox from LiquidBounce 0.43.0.
 * Copyright (c) 2015 - 2026 CCBlueX. SPDX-License-Identifier: GPL-3.0-or-later.
 */
package org.polyfrost.polyplus.client.admin.backtrack

import org.joml.Matrix4f
import org.joml.Vector3f
import org.polyfrost.polyplus.client.admin.aiming.*
import kotlin.math.max

/** Emits the original six body boxes, with standing, crouching and swimming poses. */
object BacktrackWireframe {
    data class Pose(val position: AimVector,val yaw: Float,val pitch: Float,val pose: String="Standing",val swim: Float=0f)
    private val limb=AimBox(0.0,0.0,0.0,.125,.375,.125)
    private val body=AimBox(-.125,.375,0.0,.125,.75,.125)
    private val head=AimBox(-.125,.75,-.0625,.125,1.0,.1875)
    private val leftLeg=limb.move(AimVector(-.125,0.0,0.0));private val rightLeg=limb
    private val leftArm=limb.move(AimVector(-.25,.375,0.0));private val rightArm=limb.move(AimVector(.125,.375,0.0))
    fun world(p: Pose,camera: AimVector,color: Int,outline: Int): List<MarkerQuad> {
        val out=ArrayList<MarkerQuad>()
        val root=Matrix4f().rotateY(Math.toRadians(-AimRotation.wrap(p.yaw).toDouble()).toFloat()).scale(1.9f)
        fun part(box: AimBox,matrix: Matrix4f=root,pivot: AimVector=box.center,x: Float=0f,z: Float=0f) {
            val local=Matrix4f(matrix).translate(pivot.x.toFloat(),pivot.y.toFloat(),pivot.z.toFloat())
                .rotateZ(Math.toRadians(z.toDouble()).toFloat()).rotateX(Math.toRadians(x.toDouble()).toFloat())
                .translate(-pivot.x.toFloat(),-pivot.y.toFloat(),-pivot.z.toFloat())
            out+=box(box,p.position,camera,color,outline,local)
        }
        fun bottom(b: AimBox)=AimVector(b.center.x,b.minY,b.center.z)
        when(p.pose) {
            "Crouching" -> {
                part(leftLeg.move(AimVector(0.0,0.0,.125)));part(rightLeg.move(AimVector(0.0,0.0,.125)))
                val b=body.move(AimVector(0.0,-.12,.05));part(b,pivot=bottom(b),x=28.64789f)
                for(arm in listOf(leftArm,rightArm)) {val a=arm.move(AimVector(0.0,-.12,.03));part(a,pivot=bottom(a),x=22.918312f)}
                val h=head.move(AimVector(0.0,-.18,.1));part(h,pivot=bottom(h),x=p.pitch)
            }
            "Swimming" -> {
                val c=body.center;val swimming=Matrix4f(root).translate(c.x.toFloat(),(c.y-.4375).toFloat(),c.z.toFloat())
                    .rotateX((Math.PI/2).toFloat()).translate(-c.x.toFloat(),-c.y.toFloat(),-c.z.toFloat())
                part(body,swimming);part(leftArm,swimming,z=-15f);part(rightArm,swimming,z=15f)
                part(leftLeg,swimming,z=-6f);part(rightLeg,swimming,z=6f)
                val progress=if(p.swim>0)p.swim else 1f
                part(head,swimming,bottom(head),p.pitch+(-45f-p.pitch)*progress)
            }
            else -> {
                for(b in listOf(leftLeg,rightLeg,body,leftArm,rightArm))part(b)
                part(head,pivot=bottom(head),x=p.pitch)
            }
        }
        return out
    }
    fun box(box: AimBox,position: AimVector,camera: AimVector,color: Int,outline: Int,transform: Matrix4f=Matrix4f()): List<MarkerQuad> {
        val points=box.vertices().map {v->val p=transform.transformPosition(v.toFloat(),Vector3f());position+AimVector(p.x.toDouble(),p.y.toDouble(),p.z.toDouble())}
        val out=ArrayList<MarkerQuad>()
        fun quad(a: AimVector,b: AimVector,c: AimVector,d: AimVector,color: Int) {
            out+=MarkerQuad(MarkerVertex(a,color),MarkerVertex(b,color),MarkerVertex(c,color),MarkerVertex(d,color))
        }
        if(color ushr 24!=0)for(face in arrayOf(intArrayOf(0,1,3,2),intArrayOf(4,6,7,5),intArrayOf(0,4,5,1),
            intArrayOf(2,3,7,6),intArrayOf(0,2,6,4),intArrayOf(1,5,7,3)))quad(points[face[0]],points[face[1]],points[face[2]],points[face[3]],color)
        if(outline ushr 24!=0)for(i in points.indices)for(axis in intArrayOf(1,2,4)) {
            val j=i xor axis;if(i>=j)continue
            val a=points[i];val b=points[j];val direction=b-a;val view=camera-(a+b)*.5
            val side=AimVector(direction.y*view.z-direction.z*view.y,direction.z*view.x-direction.x*view.z,direction.x*view.y-direction.y*view.x)
                .normalized()*max(.002,view.length()*.00075)
            quad(a+side,b+side,b-side,a-side,outline)
        }
        return out
    }
}
