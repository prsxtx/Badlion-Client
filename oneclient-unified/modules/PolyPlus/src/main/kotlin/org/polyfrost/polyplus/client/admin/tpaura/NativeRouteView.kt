/* RouteView/RouteRenderer adaptation, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin.tpaura

import org.polyfrost.polyplus.client.admin.AdminTpAura
import org.polyfrost.polyplus.client.admin.TpAuraOptions
import org.polyfrost.polyplus.client.admin.aiming.*
import org.polyfrost.polyplus.client.admin.backtrack.BacktrackWireframe
import org.polyfrost.polyplus.client.admin.combat.NativeTargetSelector
import kotlin.math.*
//? if > 1.8.9
import net.minecraft.world.entity.LivingEntity
//? if = 1.8.9
//import net.minecraft.entity.living.LivingEntity

class RouteRenderOptions {
    var enabled=true;var canBeCovered=false
    var route="#FF4677FF";var search="#FFFFC83C";var destination="#3C4677FF"
    var breakColor="#C8FF5555";var place="#C855FF7F";var target="#FFFF8C1A";var invalid="#FFD70909"
    var ghost=true;var fadeOut=800
    fun validate(){require(fadeOut in 0..3000);for(c in listOf(route,search,destination,breakColor,place,target,invalid))TargetRenderingOptions.argb(c)}
}
internal class NativeRouteView:TpAuraView<LivingEntity> {
    enum class State { NONE,PENDING,ACTIVE,DONE,INVALID }
    var state=State.NONE;private set
    var since=0L;private set
    var start: AimVector?=null;private set
    var destination: AimVector?=null;private set
    var path=emptyList<AimVector>();private set
    override var target: LivingEntity?=null
    override var engaged=false
    override var attackPosition: AimVector?=null
    override fun clear(){state=State.NONE;start=null;destination=null;path=emptyList();target=null;engaged=false;attackPosition=null}
    fun pending(from: AimVector,to: AimVector){state=State.PENDING;start=from;destination=to;path=emptyList()}
    override fun active(path: List<AimVector>){state=State.ACTIVE;this.path=path;start=path.firstOrNull();destination=path.lastOrNull()}
    override fun invalid(){state=State.INVALID;since=System.currentTimeMillis()}
    override fun done(){state=State.DONE;since=System.currentTimeMillis()}
}
internal object NativeRouteVisuals {
    fun quads(camera: AimVector): List<MarkerQuad> {
        if(!AdminTpAura.active())return emptyList()
        val o=TpAuraOptions.snapshot().render;if(!o.enabled)return emptyList()
        val view=AdminTpAura.view;val out=ArrayList<MarkerQuad>();val noDepth=!o.canBeCovered
        fun color(s: String,f: Float=1f): Int {val c=TargetRenderingOptions.argb(s);return(c and 0xFFFFFF)or(((c ushr 24)*f.coerceIn(0f,1f)).toInt() shl 24)}
        fun strip(a: AimVector,b: AimVector,c: Int,width: Double=1.0) {
            val d=b-a;val v=camera-(a+b)*.5
            val side=AimVector(d.y*v.z-d.z*v.y,d.z*v.x-d.x*v.z,d.x*v.y-d.y*v.x).normalized()*max(.001,v.length()*.00075*width)
            fun p(v: AimVector)=MarkerVertex(v,c)
            out+=MarkerQuad(p(a+side),p(b+side),p(b-side),p(a-side),noDepth=noDepth)
        }
        fun box(b: AimBox,c: Int) {
            val v=b.vertices()
            for(i in v.indices)for(bit in listOf(1,2,4))if(i and bit==0)strip(v[i],v[i or bit],c)
        }
        fun marker(p: AimVector,c: Int) {
            box(AimBox(p.x-.3,p.y,p.z-.3,p.x+.3,p.y+1.8,p.z+.3),c)
            box(AimBox(p.x-.5,p.y+.01,p.z-.5,p.x+.5,p.y+.02,p.z+.5),c)
        }
        val fading=view.state in listOf(NativeRouteView.State.DONE,NativeRouteView.State.INVALID)
        val fade=if(!fading)1f else if(o.fadeOut==0)0f else 1f-(System.currentTimeMillis()-view.since).toFloat()/o.fadeOut
        if(view.state!=NativeRouteView.State.NONE&&fade>0) {
            val pending=view.state==NativeRouteView.State.PENDING
            val c=color(if(view.state==NativeRouteView.State.INVALID)o.invalid else if(pending)o.search else o.route,fade)
            val path=if(pending)AdminTpAura.trip.preview?:listOfNotNull(view.start) else view.path
            path.zipWithNext().forEach {(a,b)->strip(a+AimVector(0.0,.05,0.0),b+AimVector(0.0,.05,0.0),c)}
            var remaining=.75
            for((a,b)in path.zipWithNext()) {
                val d=b-a;val length=d.length();val direction=d.normalized()
                while(remaining<length) {
                    val p=a+direction*remaining+AimVector(0.0,.05,0.0)
                    val side=AimVector(direction.z,0.0,-direction.x)*.2
                    strip(p,p-direction*.2+side,c);strip(p,p-direction*.2-side,c);remaining+=1.5
                }
                remaining-=length
            }
            if(pending) {
                val last=path.lastOrNull();val end=view.destination
                if(last!=null&&end!=null)strip(last+AimVector(0.0,.05,0.0),end+AimVector(0.0,.05,0.0),color(o.search,.35f))
                last?.let {val alpha=((sin(System.currentTimeMillis()%800/800.0*2*PI)+1)/2).toFloat();box(AimBox(it.x-.15,it.y,it.z-.15,it.x+.15,it.y+.3,it.z+.15),color(o.search,alpha))}
            }
            view.destination?.let {marker(it,color(if(view.state==NativeRouteView.State.INVALID)o.invalid else o.destination,fade))}
        }
        val server=if(AdminTpAura.trip.away)AdminTpAura.trip.position else null
        view.target?.let {target->
            val b=NativeTargetSelector.box(target);box(b,color(o.target))
            view.attackPosition?.let {marker(it,color(o.target,60f/255))}
            if(view.engaged&&server!=null)strip(server+AimVector(0.0,1.62,0.0),b.center,color(o.target))
        }
        if(o.ghost&&server!=null) {
            val r=AdminTpAura.rotation()?:NativeTargetSelector.rotation()
            out+=BacktrackWireframe.world(BacktrackWireframe.Pose(server,r.yaw,r.pitch,"Standing"),camera,
                color(if(view.engaged)o.target else o.route,50f/255),color(if(view.engaged)o.target else o.route)).map {it.copy(noDepth=noDepth)}
        }
        return out
    }
}
