/*
 * ModuleTpAura from LiquidBounce 0.43.0 (https://github.com/CCBlueX/LiquidBounce).
 * Copyright (c) 2015 - 2026 CCBlueX.
 * SPDX-License-Identifier: GPL-3.0-or-later.
 * Adaptation: the engagement state machine is independent of Minecraft mappings.
 * Native route search, packet transport, clicker, targeting and rotations are host interfaces.
 */
package org.polyfrost.polyplus.client.admin.tpaura

import org.polyfrost.polyplus.client.admin.aiming.AimVector
import org.polyfrost.polyplus.client.admin.combat.TargetSelectorOptions

class TpAuraCoreOptions {
    var range=30f
    var afterAttack="Return"
    var hold=10
    var target=TargetSelectorOptions().apply {priorities=listOf("Type","Distance")}
    var steps=TpAuraSteps()
    fun validate() {
        require(range.isFinite()&&range in 6f..100f)
        require(afterAttack in listOf("Return","Stay")&&hold in 1..40)
        target.validate();steps.validate()
    }
}

/** StepsValueGroup / Minecraft Agent Options and Pacing defaults. */
class TpAuraSteps {
    var length=5f
    var pacing="Batches"
    var perTick=3
    fun validate() {
        require(length.isFinite()&&length in 1f..9.5f)
        require(pacing in listOf("Batches","Burst","Instant")&&perTick in 1..5)
    }
}

data class TpAuraGoal(val x: Int,val y: Int,val z: Int)

/** Token retains the actual native search result; arrivalTicks comes from Route.batches. */
data class TpAuraRoute(val token: Any,val destination: AimVector,val path: List<AimVector>,val arrivalTicks: Int)

sealed interface TpAuraOutcome {
    data object Searching: TpAuraOutcome
    data object AlreadyThere: TpAuraOutcome
    data class Found(val route: TpAuraRoute): TpAuraOutcome
    data object Failed: TpAuraOutcome
}

enum class TpAuraRunState { ACTIVE,DONE,REJECTED,INVALID,CANCELLED }
enum class TpAuraFinish { HOLD,LAND }

interface TpAuraTrip {
    val available: Boolean
    val away: Boolean
    val position: AimVector
    val runState: TpAuraRunState?
    fun request(origin: AimVector,goals: List<TpAuraGoal>,maxLength: Double,steps: TpAuraSteps)
    fun poll(): TpAuraOutcome
    fun dispatch(route: TpAuraRoute,finish: TpAuraFinish): Boolean
    fun comeBack(): Boolean
    fun showReturn()
    fun undo()
    fun reset()
}

interface TpAuraView<T> {
    var target: T?
    var engaged: Boolean
    var attackPosition: AimVector?
    fun clear()
    fun active(path: List<AimVector>)
    fun invalid()
    fun done()
}

interface TpAuraContext<T> {
    val trip: TpAuraTrip
    val view: TpAuraView<T>
    /** Dead, spectator and passenger players cannot start or continue an engagement. */
    val playable: Boolean
    /** Vanilla or configured entity interaction reach, before the original 0.1 margin. */
    val interactionRange: Double
    fun targets(range: Float,selector: TargetSelectorOptions): Iterable<T>
    fun entityId(target: T): Int
    fun validate(target: T): Boolean
    fun inReach(feet: AimVector,target: T,reach: Double): Boolean
    /** Standable, visible attack positions within reach, ordered from the route origin. */
    fun attackPositions(target: T,origin: AimVector,reach: Double): List<TpAuraGoal>
    fun willClickAt(ticks: Int): Boolean
    val clickTick: Boolean
    fun facing(feet: AimVector,target: T): Boolean
    fun canAttackWithItem(): Boolean
    /** The shared clicker may emit multiple valid attacks in this tick. */
    fun click(target: T): Boolean
    fun aim(target: T,feet: AimVector)
}

/** Same six phases, retry limits, route pacing and return/stay rules as ModuleTpAura. */
class TpAuraEngine<T> {
    enum class Phase { IDLE,ROUTING,READY,APPROACH,ATTACK,RETURN }
    private class Engagement<T>(val target: T) {
        var route: TpAuraRoute?=null
        var waited=0
        var holdLeft=0
        var retries=0
        var attacked=false
    }
    var phase=Phase.IDLE;private set
    private var engagement: Engagement<T>?=null
    private var ticks=0
    private var restUntil=0
    private val unreachable=HashMap<Int,Int>()

    fun disable(c: TpAuraContext<T>) {
        c.trip.undo();reset(c);restUntil=0;unreachable.clear()
    }
    /** The transport must cancel the old world's run separately, before rebinding its body. */
    fun worldChanged(c: TpAuraContext<T>) {reset(c);unreachable.clear()}
    fun tick(o: TpAuraCoreOptions,c: TpAuraContext<T>) {
        o.validate();ticks++
        if(!c.playable){leave(c);return}
        when(phase) {
            Phase.IDLE->engage(o,c)
            Phase.ROUTING->route(o,c)
            Phase.READY->launch(o,c)
            Phase.APPROACH->approach(o,c)
            Phase.ATTACK->attack(o,c)
            Phase.RETURN->if(!c.trip.away){c.view.done();phase=Phase.IDLE}
        }
    }
    fun rotationUpdate(c: TpAuraContext<T>) {
        val e=engagement?:return
        val feet=when(phase) {
            Phase.READY,Phase.APPROACH->e.route?.destination
            Phase.ATTACK->c.trip.position
            else->null
        }?:return
        c.aim(e.target,feet)
    }
    private fun live(c: TpAuraContext<T>)=engagement?.takeIf {c.validate(it.target)}
    private fun reach(c: TpAuraContext<T>)=c.interactionRange-.1
    private fun engage(o: TpAuraCoreOptions,c: TpAuraContext<T>) {
        if(ticks<restUntil||!c.trip.available)return
        val origin=c.trip.position
        val target=c.targets(o.range,o.target).firstOrNull {(unreachable[c.entityId(it)]?:0)<=ticks}
        engagement=target?.let(::Engagement)
        if(target==null){c.view.clear();return}
        c.view.target=target
        if(c.inReach(origin,target,reach(c))){startAttack(o);return}
        val goals=c.attackPositions(target,origin,reach(c)-.4)
        if(goals.isEmpty())fail(target,c) else request(origin,goals,o,c)
    }
    private fun request(origin: AimVector,goals: List<TpAuraGoal>,o: TpAuraCoreOptions,c: TpAuraContext<T>) {
        c.trip.request(origin,goals,o.range*2.0,o.steps);phase=Phase.ROUTING
    }
    private fun route(o: TpAuraCoreOptions,c: TpAuraContext<T>) {
        val e=live(c)?:return leave(c)
        when(val result=c.trip.poll()) {
            TpAuraOutcome.Searching->Unit
            TpAuraOutcome.AlreadyThere->startAttack(o)
            is TpAuraOutcome.Found->{
                e.route=result.route;e.waited=0
                c.view.active(result.route.path);c.view.attackPosition=result.route.destination
                phase=Phase.READY;launch(o,c)
            }
            TpAuraOutcome.Failed->fail(e.target,c)
        }
    }
    private fun launch(o: TpAuraCoreOptions,c: TpAuraContext<T>) {
        val e=live(c)?:return leave(c)
        val route=e.route?:return leave(c)
        if(!c.inReach(route.destination,e.target,reach(c)))return replan(o,c)
        if(!c.willClickAt(route.arrivalTicks)&&e.waited++<10)return
        if(!c.trip.dispatch(route,if(o.afterAttack=="Return")TpAuraFinish.HOLD else TpAuraFinish.LAND))return leave(c)
        phase=Phase.APPROACH
    }
    private fun approach(o: TpAuraCoreOptions,c: TpAuraContext<T>) {
        when(c.trip.runState?:return leave(c)) {
            TpAuraRunState.ACTIVE->Unit
            TpAuraRunState.DONE->startAttack(o)
            TpAuraRunState.REJECTED->rejected(c)
            TpAuraRunState.INVALID,TpAuraRunState.CANCELLED->{c.view.invalid();c.trip.showReturn();phase=Phase.RETURN}
        }
    }
    private fun startAttack(o: TpAuraCoreOptions) {
        engagement?.run {holdLeft=o.hold;attacked=false;retries=0};phase=Phase.ATTACK
    }
    private fun attack(o: TpAuraCoreOptions,c: TpAuraContext<T>) {
        if(c.trip.runState==TpAuraRunState.REJECTED)return rejected(c)
        val e=live(c)?.takeUnless {it.attacked&&o.afterAttack=="Return"}?:return leave(c)
        val feet=c.trip.position
        if(!c.inReach(feet,e.target,reach(c)))return if(e.retries++<2)replan(o,c) else leave(c)
        c.view.engaged=true
        if(c.clickTick&&c.facing(feet,e.target)&&c.canAttackWithItem()&&c.click(e.target))e.attacked=true
        if(o.afterAttack=="Return"&&--e.holdLeft<=0)leave(c)
    }
    private fun replan(o: TpAuraCoreOptions,c: TpAuraContext<T>) {
        val target=engagement?.target?:return leave(c)
        val origin=c.trip.position
        val goals=c.attackPositions(target,origin,reach(c)-.4)
        if(goals.isEmpty())return leave(c)
        c.view.engaged=false;request(origin,goals,o,c)
    }
    private fun leave(c: TpAuraContext<T>) {
        if(phase==Phase.RETURN)return
        c.view.engaged=false;phase=if(c.trip.comeBack())Phase.RETURN else Phase.IDLE;engagement=null
    }
    private fun fail(target: T,c: TpAuraContext<T>) {
        unreachable[c.entityId(target)]=ticks+40;c.view.invalid();c.view.target=null
        engagement=null;restUntil=ticks+10;phase=Phase.IDLE
    }
    private fun rejected(c: TpAuraContext<T>) {reset(c);c.view.invalid();restUntil=ticks+20}
    private fun reset(c: TpAuraContext<T>) {c.trip.reset();phase=Phase.IDLE;engagement=null;c.view.clear()}
}
