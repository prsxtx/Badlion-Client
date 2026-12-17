/* ModuleBacktrack state transitions from LiquidBounce 0.43.0.
 * Copyright (c) 2015 - 2026 CCBlueX. SPDX-License-Identifier: GPL-3.0-or-later.
 * Shared state logic; the native lifecycle applies live authorization separately.
 */
package org.polyfrost.polyplus.client.admin.backtrack

import org.polyfrost.polyplus.client.admin.aiming.AimBox
import org.polyfrost.polyplus.client.admin.aiming.AimVector
import java.util.Random

class BacktrackSettings {
    var rangeMin=1f;var rangeMax=3f;var delayMin=100;var delayMax=150
    var nextDelayMin=0;var nextDelayMax=10;var trackingBuffer=500;var chance=50f
    var requires: Set<String> = emptySet()
    var pauseOnHurtTime=false;var hurtTime=3;var targetMode="Attack";var lastAttackTimeToWork=1000
    var esp="Wireframe";var boxColor="57242093";var boxOutline="FF242093"
    var modelOutline="00242093";var modelLightPercent=60
    var wireColor="57242093";var wireOutline="FF242093"
    fun validate() {
        require(rangeMin.isFinite()&&rangeMax.isFinite()&&rangeMin in 0f..10f&&rangeMax in rangeMin..10f)
        require(delayMin in 0..1000&&delayMax in delayMin..1000&&nextDelayMin in 0..2000&&nextDelayMax in nextDelayMin..2000)
        require(trackingBuffer in 0..2000&&chance.isFinite()&&chance in 0f..100f&&hurtTime in 0..10&&lastAttackTimeToWork in 0..5000)
        require(setOf("Click","MouseMovement","Weapon","EmptyHand","VanillaName","NotBreaking").containsAll(requires))
        require(targetMode in listOf("Attack","Range")&&esp in listOf("Box","Model","Wireframe","None")&&modelLightPercent in 0..100)
        listOf(boxColor,boxOutline,modelOutline,wireColor,wireOutline).forEach(org.polyfrost.polyplus.client.admin.aiming.TargetRenderingOptions::argb)
    }
}

/** Native snapshots are immutable so the packet thread never reads a mutable level/entity. */
class BacktrackState(private val random: Random=Random()) {
    data class Target(val id: Int,val position: AimVector,val serverPosition: AimVector,val box: AimBox,
        val eligible: Boolean,val alive: Boolean,val hurt: Int)
    data class Context(val eyes: AimVector,val playerAge: Int,val requirements: Boolean,val blocked: Boolean=false)
    enum class Action { PASS,QUEUE,FLUSH }
    @Volatile var target: Target?=null;private set
    @Volatile var position=AimVector.ZERO;private set
    @Volatile var currentDelay=100;private set
    private var lastAttack=0L;private var trackingAt=0L;private var nextAt=0L
    private var chancePassed=random.nextFloat()*100<50;private var shouldPause=false
    private var sampledRange: Pair<Int,Int>?=null
    private fun sample(low: Int,high: Int)=low+random.nextInt(high-low+1)
    @Synchronized fun reset(options: BacktrackSettings,now: Long,discard: Boolean=false,resetTimer: Boolean=true): Action {
        if(target!=null&&resetTimer)nextAt=maxOf(nextAt,now+sample(options.nextDelayMin,options.nextDelayMax))
        target=null;position=AimVector.ZERO
        return if(discard)Action.PASS else Action.FLUSH
    }
    @Synchronized fun contextTarget(snapshot: Target?) {
        val old=target?:return
        if(snapshot?.id==old.id)target=snapshot else target=old.copy(alive=false,eligible=false)
    }
    @Synchronized fun attacked(options: BacktrackSettings,context: Context,enemy: Target,now: Long): Action {
        lastAttack=now;chancePassed=random.nextFloat()*100<options.chance
        return if(options.targetMode=="Attack")processTarget(options,context,enemy,now) else Action.PASS
    }
    @Synchronized fun rangeTick(options: BacktrackSettings,context: Context,enemy: Target?,now: Long): Action {
        if(options.targetMode!="Range")return Action.PASS
        return if(enemy==null)reset(options,now) else processTarget(options,context,enemy,now)
    }
    private fun processTarget(options: BacktrackSettings,context: Context,enemy: Target,now: Long): Action {
        shouldPause=enemy.hurt>=options.hurtTime
        if(!shouldBacktrack(options,context,enemy,now))return Action.PASS
        val changed=enemy.id!=target?.id
        if(changed) {reset(options,now,resetTimer=false);position=enemy.serverPosition}
        target=enemy
        return if(changed)Action.FLUSH else Action.PASS
    }
    private fun shouldBacktrack(options: BacktrackSettings,context: Context,enemy: Target,now: Long): Boolean {
        val distance=enemy.box.nearest(context.eyes).distanceToSqr(context.eyes)
        val inRange=distance>=options.rangeMin.toDouble()*options.rangeMin&&distance<=options.rangeMax.toDouble()*options.rangeMax
        if(inRange)trackingAt=now
        return (inRange||trackingAt+options.trackingBuffer>=now)&&enemy.eligible&&context.playerAge>10&&chancePassed&&context.requirements&&
            nextAt<now&&!(options.pauseOnHurtTime&&shouldPause)&&lastAttack+options.lastAttackTimeToWork>=now&&!context.blocked
    }
    @Synchronized fun shouldQueue(options: BacktrackSettings,context: Context,now: Long): Boolean =
        target?.let {it.alive&&shouldBacktrack(options,context,it,now)}==true
    @Synchronized fun packet(options: BacktrackSettings,context: Context,now: Long,hasQueued: Boolean,
        pass: Boolean=false,flush: Boolean=false,newPosition: AimVector?=null): Action {
        if(!hasQueued&&!shouldQueue(options,context,now))return Action.PASS
        if(pass)return Action.PASS
        if(flush) {reset(options,now);return Action.FLUSH}
        val enemy=target?:return Action.PASS
        if(newPosition!=null) {
            position=newPosition
            val actual=enemy.box.move(newPosition-enemy.position).nearest(context.eyes).distanceToSqr(context.eyes)
            val displayed=enemy.box.nearest(context.eyes).distanceToSqr(context.eyes)
            if(actual<displayed)return Action.FLUSH
        }
        return Action.QUEUE
    }
    @Synchronized fun sampleDelay(options: BacktrackSettings,hasQueued: Boolean) {
        val range=options.delayMin to options.delayMax
        if(!hasQueued||sampledRange==null) {sampledRange=range;currentDelay=sample(range.first,range.second)}
    }
}
