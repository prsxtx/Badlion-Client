/* ModuleBacktrack / BlinkManager native lifecycle, LiquidBounce 0.43.0.
 * Copyright (c) 2015 - 2026 CCBlueX. SPDX-License-Identifier: GPL-3.0-or-later.
 */
package org.polyfrost.polyplus.client.admin

import io.netty.channel.ChannelHandlerContext
import net.minecraft.client.Minecraft
import net.minecraft.network.Connection
import org.badlion.client.AdminFeatures
import org.polyfrost.polyplus.client.PolyPlusConfig
import org.polyfrost.polyplus.client.admin.backtrack.*
import org.polyfrost.polyplus.client.admin.combat.CombatRequirements
import org.polyfrost.polyplus.client.admin.combat.NativeTargetSelector
import org.polyfrost.polyplus.client.admin.combat.TargetSelectorOptions
import org.polyfrost.polyplus.client.admin.inventory.AutoToolPlatform
import org.polyfrost.polyplus.client.utils.ClientPlatform
//? if > 1.8.9 {
import net.minecraft.network.protocol.Packet
import net.minecraft.world.entity.Entity
//?} else {
/*import net.minecraft.network.packet.Packet
import net.minecraft.entity.Entity
*///?}

object BacktrackOptions {
    private val options=AdminJsonOptions(BacktrackSettings::class.java,::BacktrackSettings,BacktrackSettings::validate,
        {PolyPlusConfig.adminBacktrackJson},{PolyPlusConfig.adminBacktrackJson=it})
    fun snapshot()=options.snapshot()
    fun draft()=options.draft()
    fun save(settings: BacktrackSettings)=options.save(settings)
}

object AdminBacktrack {
    private data class Frame(val connection: Connection,val listener: Any,val world: Any,
        val options: BacktrackSettings,val context: BacktrackState.Context,val state: BacktrackState)
    private data class Queued(val context: ChannelHandlerContext,val packet: Packet<*>)
    @Volatile var enabled=false;private set
    @Volatile private var frame: Frame?=null
    private val buffer=IncomingPacketBuffer<Queued>()
    private val replaying=ThreadLocal.withInitial {false}
    @JvmStatic fun isReplaying()=replaying.get()
    private val rangeSelector=TargetSelectorOptions().apply {priorities=listOf("Distance")}
    fun active()=enabled&&AdminFeatures.enabled("backtrack")
    fun setEnabled(value: Boolean) {
        reset();enabled=value&&AdminFeatures.enabled("backtrack")
        if(enabled)startTick()
    }
    fun reset() {
        enabled=false
        val previous=frame;frame=null
        if(previous!=null&&sameConnection(previous))dispatch(previous,buffer.drain(previous.connection,previous.listener,previous.world))
        buffer.context(null,null,null)
    }
    private fun sameConnection(f: Frame)=BacktrackPlatform.connection()===f.connection&&
        BacktrackPlatform.listener(f.connection)===f.listener&&AutoToolPlatform.world()===f.world
    private fun context(options: BacktrackSettings)=BacktrackState.Context(NativeTargetSelector.eye(),AutoToolPlatform.tickNumber(),CombatRequirements.met(options.requires))
    /** Main-thread snapshot and vanilla packet processing phase, before movement/tick handlers. */
    fun startTick() {
        val connection=BacktrackPlatform.connection();val listener=connection?.let(BacktrackPlatform::listener)
        val world=AutoToolPlatform.world()
        if(!active()||connection==null||listener==null||world==null||Minecraft.getInstance().player==null) {
            if(frame!=null)reset()
            return
        }
        val options=BacktrackOptions.snapshot();val previous=frame
        val state=if(previous!=null&&previous.connection===connection&&previous.listener===listener&&previous.world===world)previous.state else BacktrackState()
        buffer.context(connection,listener,world)
        val current=Frame(connection,listener,world,options,context(options),state);frame=current
        val tracked=state.target
        state.contextTarget(tracked?.let {BacktrackPlatform.entity(it.id)}?.let(BacktrackPlatform::snapshot))
        val now=System.currentTimeMillis()
        if(state.shouldQueue(options,current.context,now)) {
            dispatch(current,buffer.drain(connection,listener,world,now-state.currentDelay))
        } else if(buffer.size()>0) {
            dispatch(current,buffer.drain(connection,listener,world));state.reset(options,now)
        }
        state.sampleDelay(options,buffer.size()>0)
    }
    /** GameTick's range selection runs after the packet-processing phase, as upstream. */
    fun endTick() {
        if(!active())return
        val current=frame?:return
        if(!sameConnection(current))return
        val options=BacktrackOptions.snapshot();val ctx=context(options)
        val next=current.copy(options=options,context=ctx);frame=next
        if(options.targetMode!="Range")return
        val enemy=NativeTargetSelector.targets(options.rangeMin,options.rangeMax,rangeSelector).firstOrNull()
        val action=next.state.rangeTick(options,ctx,enemy?.let(BacktrackPlatform::snapshot),System.currentTimeMillis())
        if(action==BacktrackState.Action.FLUSH)dispatch(next,buffer.drain(next.connection,next.listener,next.world))
    }
    @JvmStatic fun attacked(entity: Entity) {
        if(!active())return
        if(frame==null)startTick()
        val current=frame?:return
        if(!sameConnection(current))return
        val options=BacktrackOptions.snapshot();val ctx=context(options)
        val next=current.copy(options=options,context=ctx);frame=next
        val action=next.state.attacked(options,ctx,BacktrackPlatform.snapshot(entity),System.currentTimeMillis())
        if(action==BacktrackState.Action.FLUSH)dispatch(next,buffer.drain(next.connection,next.listener,next.world))
    }
    /** Netty-thread entry: only the immutable main-thread snapshot and decoded packet are read. */
    @JvmStatic fun receive(context: ChannelHandlerContext,connection: Connection,packet: Packet<*>): Boolean {
        if(replaying.get())return false
        val current=frame?:return false
        if(connection!==current.connection||BacktrackPlatform.listener(connection)!==current.listener)return false
        if(!active()) {schedule(current,buffer.drain(current.connection,current.listener,current.world));return false}
        synchronized(current.state) {
            val target=current.state.target
            val next=target?.let {BacktrackPlatform.position(packet,it.id,current.state.position)}
            val action=current.state.packet(current.options,current.context,System.currentTimeMillis(),buffer.size()>0,
                pass=BacktrackPlatform.pass(packet),flush=BacktrackPlatform.flush(packet),newPosition=next)
            when(action) {
                BacktrackState.Action.PASS -> return false
                BacktrackState.Action.FLUSH -> {schedule(current,buffer.drain(current.connection,current.listener,current.world));return false}
                BacktrackState.Action.QUEUE -> {
                    if(buffer.add(current.connection,current.listener,current.world,Queued(context,packet),System.currentTimeMillis()))return true
                    // Preserve FIFO on a bounded queue's overflow, without retaining an unbounded chunk backlog.
                    schedule(current,buffer.drain(current.connection,current.listener,current.world));return false
                }
            }
        }
    }
    private fun schedule(f: Frame,packets: List<Queued>) {
        if(packets.isNotEmpty())ClientPlatform.runOnMain {dispatch(f,packets)}
    }
    private fun dispatch(f: Frame,packets: List<Queued>) {
        if(packets.isEmpty()||!sameConnection(f))return
        val before=replaying.get();replaying.set(true)
        try {for(queued in packets) {
            if(!sameConnection(f))break
            (f.connection as AdminIncomingAccess).`badlion$dispatchIncoming`(queued.context,queued.packet)
        }}finally{replaying.set(before)}
    }
    fun trackedEntity(): Entity? {
        val current=frame?.takeIf {active()&&sameConnection(it)}?:return null
        return current.state.target?.let {BacktrackPlatform.entity(it.id)}
    }
    fun trackedPosition()=frame?.takeIf {active()&&sameConnection(it)}?.state?.position
    fun queued()=buffer.size()
}
