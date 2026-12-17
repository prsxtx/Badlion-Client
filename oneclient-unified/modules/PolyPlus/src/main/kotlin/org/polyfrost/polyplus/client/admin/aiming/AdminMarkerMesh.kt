package org.polyfrost.polyplus.client.admin.aiming

import org.joml.Vector3f
import org.polyfrost.polyplus.client.render.Pose
import org.polyfrost.polyplus.client.render.VertexConsumer

/** Immutable extracted geometry; colors remain per vertex for the original gradient rings. */
class AdminMarkerMesh(val quads: List<MarkerQuad>, private val camera: AimVector) {
    fun render(pose: Pose, consumer: VertexConsumer) {
        val p=Vector3f()
        for(q in quads) {
            val a=q.b.pos-q.a.pos; val b=q.c.pos-q.a.pos
            val n=AimVector(a.y*b.z-a.z*b.y,a.z*b.x-a.x*b.z,a.x*b.y-a.y*b.x).normalized()
            fun emit(v: MarkerVertex, reverse: Boolean) {
                val relative=v.pos-camera; pose.pose().transformPosition(relative.x.toFloat(),relative.y.toFloat(),relative.z.toFloat(),p)
                val f=if(reverse)-1f else 1f
                consumer.addVertex(p.x,p.y,p.z,v.color,v.u,v.v,0,0xF000F0,n.x.toFloat()*f,n.y.toFloat()*f,n.z.toFloat()*f)
            }
            emit(q.a,false);emit(q.b,false);emit(q.c,false);emit(q.d,false)
            // Both native render types and the legacy pass disable culling. A second
            // winding would blend the same translucent surface twice.
        }
    }
}
