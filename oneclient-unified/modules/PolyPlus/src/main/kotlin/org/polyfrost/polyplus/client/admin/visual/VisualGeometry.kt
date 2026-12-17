/* ESP Box/2D/Legacy2D geometry adapted from LiquidBounce 0.43.0, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin.visual

import org.joml.Matrix4f
import org.joml.Quaternionf
import org.joml.Vector3f
import org.joml.Vector4f
import org.polyfrost.polyplus.client.admin.aiming.*
import kotlin.math.*

object VisualGeometry {
    data class Box(val bounds: AimBox,val color: Int,val health: Float=1f,val maxHealth: Float=1f)
    data class Rect(val x1: Float,val y1: Float,val x2: Float,val y2: Float,val color: Int)
    /** Merge only intersecting boxes of the same color, including transitive intersections. */
    fun merge(input: List<Box>): List<Box> {
        val boxes=ArrayList<Box>()
        for(entry in input) {
            var b=entry;var i=0
            while(i<boxes.size) {
                val a=boxes[i];val x=a.bounds;val y=b.bounds
                if(a.color==b.color&&x.minX<=y.maxX&&x.maxX>=y.minX&&x.minY<=y.maxY&&x.maxY>=y.minY&&x.minZ<=y.maxZ&&x.maxZ>=y.minZ) {
                    b=b.copy(bounds=AimBox(min(x.minX,y.minX),min(x.minY,y.minY),min(x.minZ,y.minZ),max(x.maxX,y.maxX),max(x.maxY,y.maxY),max(x.maxZ,y.maxZ)))
                    boxes.removeAt(i);i=0
                }else i++
            }
            boxes+=b
        }
        return boxes
    }
    fun box(box: AimBox,color: Int,outline: Boolean): List<MarkerQuad> {
        val points=box.vertices();val result=ArrayList<MarkerQuad>()
        fun quad(ids: IntArray,c: Int){result+=MarkerQuad(MarkerVertex(points[ids[0]],c),MarkerVertex(points[ids[1]],c),MarkerVertex(points[ids[2]],c),MarkerVertex(points[ids[3]],c))}
        for(face in arrayOf(intArrayOf(0,1,3,2),intArrayOf(4,6,7,5),intArrayOf(0,4,5,1),intArrayOf(2,3,7,6),intArrayOf(0,2,6,4),intArrayOf(1,5,7,3)))quad(face,(color and 0xFFFFFF) or (50 shl 24))
        if(outline) {
            val t=.006
            for(i in points.indices)for(axis in intArrayOf(1,2,4))if(i and axis==0) {
                val a=points[i];val b=points[i or axis];val d=b-a
                val v=if(abs(d.y)>0)AimVector(t,0.0,0.0) else AimVector(0.0,t,0.0)
                val c=(color and 0xFFFFFF) or (100 shl 24)
                result+=MarkerQuad(MarkerVertex(a-v,c),MarkerVertex(b-v,c),MarkerVertex(b+v,c),MarkerVertex(a+v,c))
            }
        }
        return result
    }
    /** Clip AABB edges at the camera plane before taking a screen rectangle. */
    fun project(bounds: AimBox,camera: AimVector,projection: Matrix4f,w: Int,h: Int): FloatArray? {
        val p=bounds.vertices().map {v->val r=v-camera;projection.transform(Vector4f(r.x.toFloat(),r.y.toFloat(),r.z.toFloat(),1f))}
        val clipped=p.filter {it.w>.001f}.toMutableList()
        for(i in p.indices)for(axis in intArrayOf(1,2,4))if(i and axis==0) {
            val a=p[i];val b=p[i or axis]
            if((a.w>.001f)!=(b.w>.001f)){val t=(.001f-a.w)/(b.w-a.w);clipped+=Vector4f(a).lerp(b,t)}
        }
        if(clipped.isEmpty())return null
        val xs=clipped.map {(it.x/it.w+1)*w/2};val ys=clipped.map {(1-it.y/it.w)*h/2}
        if(xs.any {!it.isFinite()}||ys.any {!it.isFinite()})return null
        if(xs.max()<0||xs.min()>w||ys.max()<0||ys.min()>h)return null
        return floatArrayOf(xs.min().coerceIn(-w.toFloat(),w*2f),ys.min().coerceIn(-h.toFloat(),h*2f),xs.max().coerceIn(-w.toFloat(),w*2f),ys.max().coerceIn(-h.toFloat(),h*2f))
    }
    fun screen(box: Box,rect: FloatArray,o: EspSettings,scale: Float): List<Rect> {
        val out=ArrayList<Rect>();val (x,y,x2,y2)=rect;val width=x2-x;val height=y2-y
        if(width<=0||height<=0)return out
        val t=o.outlineThickness/scale;val b=o.borderThickness/scale
        val c=(box.color and 0xFFFFFF) or 0xFF000000.toInt()
        fun fill(a: Float,d: Float,e: Float,f: Float,color: Int){if(e>a&&f>d)out+=Rect(a,d,e,f,color)}
        fun horizontal(a: Float,e: Float,d: Float){if(o.border)fill(a-b,d-b,e+b,d+t+b,0xFF000000.toInt());fill(a,d,e,d+t,c)}
        fun vertical(a: Float,d: Float,f: Float){if(o.border)fill(a-b,d-b,a+t+b,f+b,0xFF000000.toInt());fill(a,d,a+t,f,c)}
        if(o.fill)fill(x,y,x2,y2,(box.color and 0xFFFFFF) or (50 shl 24))
        if(o.outline) {
            val cw=if(o.corner)width*(1-o.gap/100)/2 else width
            val ch=if(o.corner)height*(1-o.gap/100)/2 else height
            horizontal(x-t/2,x+cw,y-t/2);horizontal(x2-cw,x2+t/2,y-t/2)
            horizontal(x-t/2,x+cw,y2-t/2);horizontal(x2-cw,x2+t/2,y2-t/2)
            vertical(x-t/2,y-t/2,y+ch);vertical(x-t/2,y2-ch,y2+t/2)
            vertical(x2-t/2,y-t/2,y+ch);vertical(x2-t/2,y2-ch,y2+t/2)
        }
        if(o.healthBar&&box.maxHealth>0) {
            val ratio=(box.health/box.maxHealth).coerceIn(0f,1f);val left=x-(o.healthSpacing+2)/scale
            fill(left-1/scale,y-1/scale,left+2/scale,y2+1/scale,0xFF000000.toInt())
            val color=0xFF000000.toInt() or ((255*(1-ratio)).toInt() shl 16) or ((255*ratio).toInt() shl 8)
            fill(left,y2-height*ratio,left+1/scale,y2,color)
        }
        return out
    }
    fun legacy(position: AimVector,height: Double,rotation: Quaternionf,o: EspSettings,color: Int): List<MarkerQuad> {
        val result=ArrayList<MarkerQuad>();val right=rotation.transform(Vector3f(1f,0f,0f))
        fun point(x: Double,y: Double)=position+AimVector(-right.x*x*o.legacyScale,-y*o.legacyScale+o.legacyYOffset,-right.z*x*o.legacyScale)
        fun rect(r: DoubleArray,c: Int,dy: Double){result+=MarkerQuad(MarkerVertex(point(r[0],r[1]+dy),c),MarkerVertex(point(r[2],r[1]+dy),c),MarkerVertex(point(r[2],r[3]+dy),c),MarkerVertex(point(r[0],r[3]+dy),c))}
        val top=arrayOf(doubleArrayOf(-7.0,2.0,-4.0,3.0),doubleArrayOf(4.0,2.0,7.0,3.0),doubleArrayOf(-7.0,.5,-6.0,3.0),doubleArrayOf(6.0,.5,7.0,3.0))
        val topBg=arrayOf(doubleArrayOf(-7.0,3.0,-4.0,3.3),doubleArrayOf(4.0,3.0,7.0,3.3),doubleArrayOf(-7.3,.5,-7.0,3.3),doubleArrayOf(7.0,.5,7.3,3.3))
        val bottom=arrayOf(doubleArrayOf(4.0,-20.0,7.0,-19.0),doubleArrayOf(-7.0,-20.0,-4.0,-19.0),doubleArrayOf(6.0,-20.0,7.0,-17.5),doubleArrayOf(-7.0,-20.0,-6.0,-17.5))
        val bottomBg=arrayOf(doubleArrayOf(7.0,-20.0,7.3,-17.5),doubleArrayOf(-7.3,-20.0,-7.0,-17.5),doubleArrayOf(4.0,-20.3,7.3,-20.0),doubleArrayOf(-7.3,-20.3,-4.0,-20.0))
        top.forEach {rect(it,color,0.0)};topBg.forEach {rect(it,o.legacyBackgroundAlpha shl 24,0.0)}
        bottom.forEach {rect(it,color,21-height*12)};bottomBg.forEach {rect(it,o.legacyBackgroundAlpha shl 24,21-height*12)}
        return result
    }
}
