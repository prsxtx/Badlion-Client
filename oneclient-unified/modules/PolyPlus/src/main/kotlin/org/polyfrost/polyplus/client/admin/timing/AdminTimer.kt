/* Native lifecycle for LiquidBounce's Timer, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin.timing

import net.minecraft.client.Minecraft
import org.badlion.client.AdminFeatures
import org.polyfrost.polyplus.client.admin.inventory.AutoToolPlatform
import org.polyfrost.polyplus.client.admin.simulation.SimulationScope

/** Only installed private modules can request timing. Every native hook rechecks authority. */
object AdminTimer {
    interface Participant {
        fun running(): Boolean
        fun worldChanged()
        fun revoked()
        fun beforePackets()
        fun resumeTick()
        fun tick()
        fun beforePlayerTick()
        fun afterPlayerTick()
        fun received(packet: Any)
    }
    val ledger=TimerLedger()
    var participant: Participant?=null
    private val supplements=ArrayList<Participant>()
    fun register(value:Participant){if(value !in supplements)supplements+=value}
    private inline fun eachRunning(action:(Participant)->Unit) {
        participant?.let {if(it.running())action(it)}
        for(p in supplements)if(p.running())action(p)
    }
    private inline fun each(action:(Participant)->Unit) {
        participant?.let(action);for(p in supplements)action(p)
    }
    private var world: Any?=null
    private var player: Any?=null
    private var coupled=false
    private var modifiedFrame=false
    private fun allowed(): Boolean {
        if(participant?.running()!=true&&!supplements.any {it.running()})return false
        return AdminFeatures.enabled()&&Minecraft.getInstance().player!=null&&AutoToolPlatform.world()!=null
    }
    private fun synchronize(): Boolean {
        if(!allowed()) {
            if(coupled){ledger.reset();world=null;player=null;coupled=false;each {it.revoked()}}
            return false
        }
        val currentWorld=AutoToolPlatform.world();val currentPlayer=Minecraft.getInstance().player
        if(world!==currentWorld||player!==currentPlayer) {
            ledger.reset();world=currentWorld;player=currentPlayer;eachRunning {it.worldChanged()}
        }
        coupled=true;return true
    }
    @JvmStatic fun frameStart() {modifiedFrame=false;synchronize()}
    @JvmStatic fun scaleFrame(delta: Float): Float {
        if(!synchronize())return delta
        modifiedFrame=true;return ledger.scaleFrame(delta)
    }
    @JvmStatic fun frameTicks(ticks: Int,index: Int): Int {
        if(!synchronize())return if(modifiedFrame&&index>0)index else ticks
        return ledger.frameTicks(ticks,index)
    }
    @JvmStatic fun partial(original: Float)=if(allowed()&&ledger.isHeld)1f else original
    @JvmStatic fun speed()=if(allowed())ledger.speed else 1f
    @JvmStatic fun incoming(packet: Any) {if(AdminFeatures.enabled())eachRunning {it.received(packet)}}
    @JvmStatic fun beforePackets() {if(synchronize())eachRunning {it.beforePackets()}}
    @JvmStatic fun gameTick() {
        if(!synchronize())return
        eachRunning {it.resumeTick()};ledger.tickRequests();eachRunning {it.tick()}
    }
    @JvmStatic fun playerStart(entity: Any) {
        if(SimulationScope.active()||entity!==Minecraft.getInstance().player||!synchronize())return
        eachRunning {it.beforePlayerTick()}
    }
    @JvmStatic fun playerEnd(entity: Any) {
        if(SimulationScope.active()||entity!==Minecraft.getInstance().player||!synchronize())return
        ledger.playerTick();eachRunning {it.afterPlayerTick()}
    }
    fun reset() {ledger.reset();world=null;player=null;coupled=false;modifiedFrame=false}
}
