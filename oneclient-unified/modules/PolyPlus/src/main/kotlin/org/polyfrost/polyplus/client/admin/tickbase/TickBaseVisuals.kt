/* TickBaseVisuals from LiquidBounce 0.43.0, CCBlueX, GPL-3.0-or-later.
 * Lines are emitted as camera-facing strips for the shared seven-version renderer.
 */
package org.polyfrost.polyplus.client.admin.tickbase

import net.minecraft.client.Minecraft
import org.polyfrost.polyplus.client.admin.AdminTickBase
import org.polyfrost.polyplus.client.admin.TickBaseOptions
import org.polyfrost.polyplus.client.admin.aiming.*
import org.polyfrost.polyplus.client.admin.backtrack.BacktrackWireframe
import org.polyfrost.polyplus.client.admin.combat.NativeTargetSelector
import org.polyfrost.polyplus.client.admin.timing.AdminTimer
import kotlin.math.*

internal object TickBaseVisuals {
    private data class Afterimage(val position: AimVector,val yaw: Float,val pose: String,val time: Long)
    private var afterimage: Afterimage?=null
    private var ahead=false
    fun reset(){afterimage=null;ahead=false}
    private fun pose(): String {
        val player=Minecraft.getInstance().player?:return "Standing"
        //? if > 1.8.9
        return when(player.pose.name){"CROUCHING"->"Crouching";"SWIMMING"->"Swimming";else->"Standing"}
        //? if = 1.8.9
        //return if(player.isSneaking)"Crouching" else "Standing"
    }
    fun afterTick() {
        val player=Minecraft.getInstance().player?:return
        val was=ahead;ahead=AdminTimer.ledger.bursting||AdminTimer.speed()>1f
        if(ahead&&!was)afterimage=Afterimage(NativeTargetSelector.position(player)-TickBaseForecast.motion(player),
            NativeTargetSelector.rotation().yaw,pose(),System.nanoTime()/1_000_000)
    }
    private fun fade(color: Int,fraction: Float)=(color and 0xFFFFFF) or (((color ushr 24)*fraction.coerceIn(0f,1f)).toInt() shl 24)
    fun quads(camera: AimVector,partial: Float): List<MarkerQuad> {
        if(!AdminTickBase.active())return emptyList()
        val o=TickBaseOptions.snapshot();if(!o.visuals.enabled)return emptyList()
        val player=Minecraft.getInstance().player?:return emptyList()
        val color=TargetRenderingOptions.argb(o.visuals.color)
        val position=NativeTargetSelector.position(player)
        val origin=position-TickBaseForecast.motion(player)*(1-partial.toDouble())
        val out=ArrayList<MarkerQuad>()
        fun quad(a: AimVector,b: AimVector,c: AimVector,d: AimVector,ca: Int,cb: Int=ca,cc: Int=ca,cd: Int=ca) {
            out+=MarkerQuad(MarkerVertex(a,ca),MarkerVertex(b,cb),MarkerVertex(c,cc),MarkerVertex(d,cd))
        }
        fun strip(a: AimVector,b: AimVector,colorA: Int,colorB: Int,width: Double) {
            val direction=b-a;val view=camera-(a+b)*.5
            val side=AimVector(direction.y*view.z-direction.z*view.y,direction.z*view.x-direction.x*view.z,direction.x*view.y-direction.y*view.x)
                .normalized()*max(.001,view.length()*.00075*width)
            quad(a+side,b+side,b-side,a-side,colorA,colorB,colorB,colorA)
        }
        fun ring(inner: Double,outer: Double,start: Double,sweep: Double,segments: Int,inside: Int,outside: Int) {
            val base=origin+AimVector(0.0,.01,0.0)
            for(i in 0 until segments) {
                val a=start+sweep*i/segments;val b=start+sweep*(i+1)/segments
                fun p(angle: Double,radius: Double)=base+AimVector(cos(angle)*radius,0.0,sin(angle)*radius)
                quad(p(a,inner),p(b,inner),p(b,outer),p(a,outer),inside,inside,outside,outside)
            }
        }
        if(o.visuals.balanceRing) {
            ring(.596,.604,0.0,2*PI,64,fade(color,.2f),fade(color,.2f))
            val fraction=if(o.maxBalance>0)(AdminTimer.ledger.balance/o.maxBalance).coerceIn(0f,1f) else 0f
            if(fraction>0f) {
                val sweep=fraction*2*PI;val start=Math.toRadians(NativeTargetSelector.rotation().yaw+90.0)-sweep/2
                ring(.56,.64,start,sweep,max(2,(48*fraction).toInt()),fade(color,.35f),color)
            }
        }
        fun ghostFade(eyes: AimVector)=((sqrt(camera.distanceToSqr(eyes))-.8)/1.2).toFloat().coerceIn(0f,1f)
        val plan=AdminTickBase.engine.plan
        val landing=plan.landing
        val hit=plan.hit
        val eyeHeight=NativeTargetSelector.eye().y-position.y
        if(landing!=null&&landing>0&&hit!=null&&plan.path.size>landing) {
            val path=listOf(origin)+plan.path.subList(1,landing+1).map {it.pos}
            path.zipWithNext().forEach {(a,b)->strip(a+AimVector(0.0,.02,0.0),b+AimVector(0.0,.02,0.0),color,color,3.0)}
            val at=plan.path[landing].pos;val eyes=at+AimVector(0.0,eyeHeight,0.0);val f=ghostFade(eyes)
            val rotation=AimRotation.lookingAt(hit.point,eyes)
            if(f>0)out+=BacktrackWireframe.world(BacktrackWireframe.Pose(at,rotation.yaw,rotation.pitch,pose()),camera,fade(color,.12f*f),fade(color,.9f*f))
            strip(eyes,hit.point,fade(color,.05f),color,1.0)
        }
        afterimage?.let {image->
            val f=(1f-(System.nanoTime()/1_000_000-image.time)/450f)*ghostFade(image.position+AimVector(0.0,eyeHeight,0.0))
            if(f>0)out+=BacktrackWireframe.world(BacktrackWireframe.Pose(image.position,image.yaw,0f,image.pose),camera,fade(color,.08f*f),fade(color,.6f*f))
        }
        return out
    }
}
