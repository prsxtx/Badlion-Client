/* Trip/Teleports/Teleport from Minecraft Agent, CCBlueX, GPL-3.0-or-later.
 * Native binding uses the original route/collision algorithms. Search slices stay
 * on the client thread so legacy Block.addCollisions never races vanilla rendering.
 */
@file:OptIn(net.ccbluex.agent.InternalAgentApi::class)
package org.polyfrost.polyplus.client.admin.tpaura

import net.ccbluex.agent.math.BlockPos
import net.ccbluex.agent.math.Vec3
import net.ccbluex.agent.pathfinder.route.*
import net.ccbluex.agent.pathfinder.teleport.*
import net.ccbluex.agent.pathfinder.terrain.Terrain
import org.polyfrost.polyplus.client.admin.aiming.AimVector

internal fun AimVector.agent()=Vec3(x,y,z)
internal fun Vec3.aim()=AimVector(x,y,z)

internal interface TeleportBody {
    val world: Any?
    val position: AimVector
    val onGround: Boolean
    val riding: Boolean
    fun send(position: AimVector,onGround: Boolean)
    fun land(position: AimVector)
}

/** One world/connection-scoped excursion. A return remains active after disabling. */
internal class AgentTeleportTrip(private val body: TeleportBody,private val view: TpAuraView<*>) : TpAuraTrip {
    private var identity: Any?=null
    private var level: NativeRouteWorld?=null
    private var terrain: Terrain?=null
    private var search: Search<Route>?=null
    private var goals=emptyList<BlockPos>()
    private var origin: Vec3?=null
    private var maxLength=0.0
    private var options=TpAuraSteps()
    private var run: Run?=null
    private var server: Vec3?=null
    private var serverGround=false
    private val trail=ArrayList<Vec3>()
    private var dirty=false
    var preview: List<AimVector>?=null;private set
    override val available get()=run?.moving!=true
    override val away get()=server!=null
    override val position get()=server?.aim()?:body.position
    override val runState get()=run?.state
    val rewritesMovement get()=server!=null
    val sentGround get()=serverGround
    val path get()=run?.route?.path?.map(Vec3::aim)
    val returning get()=run?.resync==true
    private class Run(val route: Route,val batches: IntArray,val finish: TpAuraFinish?,val resync: Boolean=false) {
        var state=TpAuraRunState.ACTIVE
        var packet=0;var batch=0
        val moving get()=state==TpAuraRunState.ACTIVE
    }
    private fun bind(): Boolean {
        if(identity===body.world&&level!=null)return true
        cancel();identity=body.world
        if(identity==null)return false
        level=NativeRouteWorld();terrain=Terrain(level!!);return true
    }
    fun changed() {dirty=true}
    override fun request(origin: AimVector,goals: List<TpAuraGoal>,maxLength: Double,steps: TpAuraSteps) {
        if(!bind())return
        this.origin=origin.agent();this.goals=goals.map {BlockPos(it.x,it.y,it.z)}
        this.maxLength=maxLength;options=steps;newSearch()
        (view as? NativeRouteView)?.pending(origin,goals.first().let {AimVector(it.x+.5,it.y.toDouble(),it.z+.5)})
    }
    private fun newSearch() {
        terrain=Terrain(level!!);dirty=false
        val limits=Limits(maxLength,visitedNodesPerSlice=1)
        search=if(options.pacing=="Instant")DirectSearch(terrain!!,origin!!,goals,limits)
            else WaypointSearch(terrain!!,origin!!,goals,limits,options.length.toDouble())
    }
    override fun poll(): TpAuraOutcome {
        if(!bind())return TpAuraOutcome.Failed
        if(dirty&&search!=null)newSearch()
        val search=search?:return TpAuraOutcome.Searching
        // A* node order and total computation budget stay upstream; host scheduling
        // limits the number of slices per frame rather than querying live worlds off-thread.
        val started=System.nanoTime()
        var result: Outcome<Route>
        do {result=search.advance()}while(result==Outcome.Searching&&System.nanoTime()-started<1_000_000)
        preview=search.preview()?.map(Vec3::aim)
        return when(result) {
            Outcome.Searching->TpAuraOutcome.Searching
            Outcome.AlreadyThere->{this.search=null;TpAuraOutcome.AlreadyThere}
            is Outcome.Failed->{this.search=null;TpAuraOutcome.Failed}
            is Outcome.Found->{
                this.search=null;val route=result.value
                if(options.pacing=="Burst"&&!route.fitsOneTick)TpAuraOutcome.Failed else TpAuraOutcome.Found(
                    TpAuraRoute(route,route.destination.aim(),route.path.map(Vec3::aim),if(options.pacing=="Batches")route.batches(options.perTick).size else 1))
            }
        }
    }
    override fun dispatch(route: TpAuraRoute,finish: TpAuraFinish): Boolean {
        if(!bind()||!available||body.riding)return false
        val native=route.token as? Route?:return false
        val current=position.agent();val drift=current.distanceToSqr(native.start)
        if(drift>4.0)return false
        terrain=Terrain(level!!)
        val linked=if(drift<=Route.SAME_POSITION_SQ)native else native.startingAt(current,terrain!!,options.length.toDouble())?:return false
        if(server==null){trail.clear();trail+=current}
        run=Run(linked,batches(linked),finish);server=current;serverGround=body.onGround
        return true
    }
    private fun batches(route: Route)=route.batches(if(options.pacing=="Batches")options.perTick else route.mechanics.maxPacketsPerTick)
    override fun comeBack(): Boolean {search=null;preview=null;if(!away)return false;undo();return true}
    override fun showReturn() {run?.takeIf {it.resync}?.let {view.active(it.route.path.map(Vec3::aim))}}
    override fun undo() {
        if(!away){reset();return}
        if(!bind())return
        val old=run
        if(old?.resync==true&&old.moving)return
        old?.takeIf {it.moving}?.state=TpAuraRunState.CANCELLED
        val current=server?:return
        val back=ArrayList<Vec3>();back+=current
        for(point in trail.asReversed())if(point.distanceToSqr(back.last())>Route.SAME_POSITION_SQ)back+=point
        if(back.size<2){release();return}
        terrain=Terrain(level!!)
        val route=Route.plan(terrain!!,back,options.length.toDouble())
        if(route==null){body.land(current.aim());release();return}
        run=Run(route,batches(route),null,true);showReturn()
    }
    fun setback() {run?.state=TpAuraRunState.REJECTED;release();search=null;preview=null}
    fun cancel() {run?.state=TpAuraRunState.CANCELLED;run=null;release();search=null;preview=null;level=null;terrain=null;identity=null;dirty=false}
    override fun reset() {search=null;preview=null;if(run?.moving!=true)run=null}
    private fun release(){server=null;trail.clear()}
    fun tick() {
        if(identity!==body.world){cancel();return}
        val current=run?:return
        if(!current.moving)return
        if(dirty){terrain=Terrain(level!!);dirty=false}
        val size=current.batches.getOrNull(current.batch++)?:0
        repeat(size) {
            val step=current.route.steps[current.packet]
            val before=server?:current.route.start
            if(!terrain!!.sweep(before,step.position)) {
                current.state=TpAuraRunState.INVALID;undo();return
            }
            body.send(step.position.aim(),step.onGround)
            server=step.position;serverGround=step.onGround;current.packet++
            val reached=current.route.points[step.segment+1]
            if(!current.resync&&step.position.distanceToSqr(reached)<Route.SAME_POSITION_SQ)trail+=reached
        }
        if(current.packet>=current.route.steps.size) {
            current.state=TpAuraRunState.DONE
            when {current.resync->release();current.finish==TpAuraFinish.LAND->{body.land(current.route.destination.aim());release()}}
        }
    }
}
