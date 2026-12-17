/* TimerBoost / BurstMode from LiquidBounce 0.43.0.
 * Copyright (c) 2015 - 2026 CCBlueX. SPDX-License-Identifier: GPL-3.0-or-later.
 * Coroutine waits are explicit game-tick stages; held frames never advance them.
 */
package org.polyfrost.polyplus.client.admin.tickbase

import org.polyfrost.polyplus.client.admin.aiming.AimVector
import org.polyfrost.polyplus.client.admin.timing.TimerLedger
import java.util.Random
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

data class TickSnapshot(val pos: AimVector,val onGround: Boolean,val fallDistance: Double) {
    val falling get()=!onGround&&fallDistance>0.0
}
data class TickHit(val entity: Any,val point: AimVector)

interface TickBaseContext {
    val eyeHeight: Double
    val usingItem: Boolean
    val riding: Boolean
    val blink: Boolean
    val prefersCritical: Boolean
    fun snapshots(count: Int,current: Boolean=false): List<TickSnapshot>
    fun hitAt(eyes: AimVector): TickHit?
    fun requirements(hit: AimVector): Boolean
    fun cooldownReady(delay: Int): Boolean
    fun auraClicksAt(tick: Int): Boolean=true
    fun paysOff(hit: TickHit,path: List<TickSnapshot>,landing: Int,delay: Int): Boolean
    fun enemyWithin(range: Float): Boolean
}

class TickBaseEngine(private val timer: TimerLedger,private val running: ()->Boolean,
                     private val random: Random=Random()) {
    data class Plan(val path: List<TickSnapshot> = emptyList(),val landing: Int?=null,val hit: TickHit?=null)
    private enum class Stage {IDLE,AFTER_HOLD,BEFORE_HOLD_BURST,AFTER_HOLD_BURST,AFTER_EARLY_BURST,AFTER_EARLY_HOLD,COOLDOWN}
    private var stage=Stage.IDLE
    private var remaining=0
    private var mode=""
    private var rolled: Boolean?=null
    private var boosting=false
    private var cooldown=0
    private var walkAfterHold: Int?=null
    private var plannedBalance=Float.NaN
    private var delay=0
    private var plannedBurst=0
    private var earlyDebt=0
    val busy get()=stage!=Stage.IDLE
    var plan=Plan();private set
    private val speedProvider=TimerLedger.Provider(running)
    private val holdProvider=TimerLedger.Provider {running()&&busy}
    private fun sample(low: Int,high: Int)=low+random.nextInt(high-low+1)
    private fun roll(o: TickBaseSettings)=rolled?: (random.nextFloat()*100<o.chance).also {rolled=it}
    fun reset() {
        timer.release(speedProvider);timer.release(holdProvider)
        mode="";stage=Stage.IDLE;remaining=0;walkAfterHold=null;rolled=null;boosting=false;cooldown=0;plan=Plan()
    }
    private fun sync(o: TickBaseSettings) {if(mode!=o.mode){reset();mode=o.mode}}
    private fun eyes(s: TickSnapshot,c: TickBaseContext)=s.pos+AimVector(0.0,c.eyeHeight,0.0)
    private fun show(path: List<TickSnapshot>,landing: Int?,hit: TickHit?) {plan=Plan(path,landing,hit)}
    /** The coroutine resumes before the ordinary GameTick handlers in upstream. */
    fun resume(o: TickBaseSettings,c: TickBaseContext) {
        sync(o)
        if(!running()){reset();return}
        if(!busy)return
        if(remaining>0)remaining--
        var transitions=0
        while(busy&&remaining==0) {
            check(++transitions<=8)
            when(stage) {
                Stage.AFTER_HOLD -> {
                    walkAfterHold=null
                    val ticks=burstPlan(o,c,delay+1,true)?.minus(delay+1)
                    if(ticks==null||ticks>timer.balance) {
                        rolled=null;stage=Stage.COOLDOWN;remaining=sample(o.cooldownMin,o.cooldownMax)
                    } else {plannedBurst=ticks;stage=Stage.BEFORE_HOLD_BURST;remaining=delay}
                }
                Stage.BEFORE_HOLD_BURST -> {
                    val burst=timer.burst(plannedBurst,0..o.maxBalance+o.holdFirst.maxTicks)
                    plan=Plan();stage=Stage.AFTER_HOLD_BURST;remaining=burst+sample(o.cooldownMin,o.cooldownMax)
                }
                Stage.AFTER_EARLY_BURST -> {
                    timer.hold(holdProvider,earlyDebt);stage=Stage.AFTER_EARLY_HOLD
                    remaining=1+sample(o.cooldownMin,o.cooldownMax)
                }
                Stage.COOLDOWN,Stage.AFTER_HOLD_BURST,Stage.AFTER_EARLY_HOLD -> {
                    stage=Stage.IDLE;walkAfterHold=null
                }
                else -> break
            }
        }
    }
    /** Called once for every actual game tick, including the ticks of a burst. */
    fun tick(o: TickBaseSettings,c: TickBaseContext) {
        sync(o)
        if(!running()){reset();return}
        if(mode!="Timer"&&!busy)startBurst(o,c)
        val speed=if(mode=="Timer")timerSpeed(o,c) else 1f.takeIf {busy}
        val charge=if(speed==null&&o.chargeSpeed<1f&&timer.balance<o.maxBalance&&
            (o.chargeWhileUsingItem||!c.usingItem)&&c.enemyWithin(o.chargeRange)&&
            c.snapshots(1,true).firstOrNull()?.let {c.hitAt(eyes(it,c))}==null)o.chargeSpeed else null
        (speed?:charge)?.let {timer.requestSpeed(speedProvider,it,20)}
    }
    private fun timerSpeed(o: TickBaseSettings,c: TickBaseContext): Float? {
        if(cooldown>0)cooldown--
        val ticks=if(o.boostSpeed<=1f)0 else min((timer.spendable(0..o.maxBalance)/(1f-1f/o.boostSpeed)).toInt(),100)
        val snapshots=c.snapshots(ticks+1)
        val end=min(ticks,snapshots.lastIndex)
        var landing: Int?=null;var hit: TickHit?=null
        for(i in 0..end) {
            val found=c.hitAt(eyes(snapshots[i],c))
            if(found!=null){landing=i;hit=found;break}
        }
        val path=if(landing!=null)snapshots.take(landing+1) else snapshots.take(end+1)
        val landingDelay=ceil((landing?:0)/o.boostSpeed).toInt()
        val target=hit?.takeIf {
            val complete=c.snapshots(path.size+o.advantage.knockbackTicks)
            c.requirements(it.point)&&c.cooldownReady(landingDelay)&&c.paysOff(it,complete,path.lastIndex,landingDelay)
        }
        show(path,landing.takeIf {target!=null},target)
        val boost=landing!=null&&landing>0&&target!=null&&cooldown<=0&&roll(o)
        if(boosting&&!boost)cooldown=sample(o.cooldownMin,o.cooldownMax)
        boosting=boost
        if(landing==null||landing==0)rolled=null
        return when {boost->o.boostSpeed;landing==0->1f;else->null}
    }
    private fun startBurst(o: TickBaseSettings,c: TickBaseContext) {
        plan=Plan()
        if(c.riding||c.blink)return
        val hold=mode=="HoldFirst";val options=if(hold)o.holdFirst else o.burstFirst
        delay=sample(options.delayMin,options.delayMax)
        val walk=if(hold)delay+2 else 1
        val ticks=burstPlan(o,c,walk,false)
        if(ticks==null){rolled=null;return}
        if(!roll(o))return
        rolled=null
        if(hold) {
            stage=Stage.AFTER_HOLD;walkAfterHold=delay+1;plannedBalance=Float.NaN
            timer.hold(holdProvider,options.maxTicks);remaining=1
        } else {
            val charged=timer.balance.toInt().coerceIn(0,o.maxBalance)
            val burst=timer.burst(ticks-walk,-options.maxTicks..o.maxBalance)
            earlyDebt=max(0,burst-charged);plan=Plan()
            stage=Stage.AFTER_EARLY_BURST;remaining=burst+sample(options.delayMin,options.delayMax)
            // A zero wait resumes in this tick just as waitTicks(0) does.
            if(remaining==0)resume(o,c)
        }
    }
    /** Packet processing continues even when no game tick is allowed to run. */
    fun packetPhase(o: TickBaseSettings,c: TickBaseContext) {
        sync(o)
        val walk=walkAfterHold?:return
        if(timer.balance==plannedBalance)return
        plannedBalance=timer.balance
        val ticks=burstPlan(o,c,walk,true)
        if(ticks==null||ticks-walk<=timer.balance){walkAfterHold=null;timer.hold(holdProvider,0)}
    }
    private fun burstPlan(o: TickBaseSettings,c: TickBaseContext,walk: Int,current: Boolean): Int? {
        val options=if(mode=="HoldFirst")o.holdFirst else o.burstFirst
        val simulated=c.snapshots(walk+options.maxTicks+1+o.advantage.knockbackTicks,current)
        val path=simulated.take(walk+options.maxTicks+1)
        val hits=path.map {c.hitAt(eyes(it,c))}
        val first=hits.indexOfFirst {it!=null}.takeIf {it>=0}
        if(first==null){show(path,null,null);return null}
        val landing=path.indices.filter {tick->
            val hit=hits[tick]?:return@filter false
            val wait=if(mode=="HoldFirst")walk+max(0,tick-walk-timer.balance.toInt()) else walk
            tick>walk&&c.auraClicksAt(tick-1)&&c.cooldownReady(wait)&&c.paysOff(hit,simulated,tick,wait)
        }
        val critical=landing.firstOrNull {c.prefersCritical&&path[it].falling}
        val ticks=critical?:landing.firstOrNull().takeIf {first>walk}
        val hit=ticks?.let {hits[it]}?.takeIf {c.requirements(it.point)}
        show(path,ticks.takeIf {hit!=null},hit)
        return ticks.takeIf {hit!=null}
    }
}
