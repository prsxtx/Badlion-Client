/* PlacementRenderer/BlockCuller adaptation. CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin.scaffold
import org.polyfrost.polyplus.client.admin.AdminScaffold
import org.polyfrost.polyplus.client.admin.ScaffoldOptions
import org.polyfrost.polyplus.client.admin.aiming.*
import kotlin.math.*

internal object ScaffoldVisuals {
    private fun ease(curve:String,v:Double):Double {val t=v.coerceIn(0.0,1.0);return when(curve){"QuadIn"->t*t;"QuadOut"->t*(2-t);"QuadInOut"->if(t<.5)2*t*t else -1+(4-2*t)*t;"ExponentialIn"->if(t==0.0)0.0 else 2.0.pow(10*t-10);"ExponentialOut"->if(t==1.0)1.0 else 1-2.0.pow(-10*t);"None"->1.0;else->t}}
    fun quads(camera:AimVector):List<MarkerQuad> {
        if(!AdminScaffold.active())return emptyList()
        val o=ScaffoldOptions.snapshot();if(!o.render)return emptyList()
        val now=System.nanoTime()/1_000_000
        val records=AdminScaffold.placements
        while(records.isNotEmpty()&&now-records.first().second>o.inTime+o.outTime)records.removeFirst()
        val visible=records.map {it.first}.toSet();val out=ArrayList<MarkerQuad>()
        fun color(raw:String,alpha:Double):Int {val c=TargetRenderingOptions.argb(raw);return(c and 0xffffff)or(((c ushr 24)*alpha.coerceIn(0.0,1.0)).toInt() shl 24)}
        for((p,time)in records) {
            val elapsed=now-time;val entering=elapsed<o.inTime
            val t=if(entering)if(o.inTime==0)1.0 else elapsed.toDouble()/o.inTime else if(o.outTime==0)1.0 else (elapsed-o.inTime).toDouble()/o.outTime
            val size=if(entering)o.startSize+(1-o.startSize)*ease(o.startCurve,t) else 1+(o.endSize-1)*ease(o.endCurve,t)
            val alpha=if(entering)ease(o.fadeInCurve,t) else 1-ease(o.fadeOutCurve,t)
            val center=AimVector(p.x+.5,p.y+.5,p.z+.5);val half=size/2
            val box=AimBox(center.x-half,center.y-half,center.z-half,center.x+half,center.y+half,center.z+half)
            val v=box.vertices();val fill=color(o.color,alpha);val edge=color(o.outlineColor,alpha)
            val faces=listOf(intArrayOf(0,1,3,2),intArrayOf(4,6,7,5),intArrayOf(0,4,5,1),intArrayOf(2,3,7,6),intArrayOf(0,2,6,4),intArrayOf(1,5,7,3))
            val neighbor=listOf(Triple(-1,0,0),Triple(1,0,0),Triple(0,-1,0),Triple(0,1,0),Triple(0,0,-1),Triple(0,0,1))
            for(i in faces.indices) {
                val d=neighbor[i]
                if(o.clump&&net.ccbluex.agent.math.BlockPos(p.x+d.first,p.y+d.second,p.z+d.third) in visible)continue
                val face=faces[i];out+=MarkerQuad(MarkerVertex(v[face[0]],fill),MarkerVertex(v[face[1]],fill),MarkerVertex(v[face[2]],fill),MarkerVertex(v[face[3]],fill))
            }
            for(i in v.indices)for(bit in listOf(1,2,4))if(i and bit==0) {
                val a=v[i];val b=v[i or bit];val d=b-a;val view=camera-(a+b)*.5
                val side=AimVector(d.y*view.z-d.z*view.y,d.z*view.x-d.x*view.z,d.x*view.y-d.y*view.x).normalized()*max(.001,view.length()*.00075)
                out+=MarkerQuad(MarkerVertex(a+side,edge),MarkerVertex(b+side,edge),MarkerVertex(b-side,edge),MarkerVertex(a-side,edge))
            }
        }
        return out
    }
}
