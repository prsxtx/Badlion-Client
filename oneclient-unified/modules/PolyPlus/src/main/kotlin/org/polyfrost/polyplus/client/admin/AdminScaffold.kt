/* Native Scaffold host for LiquidBounce 0.43.0. CCBlueX, GPL-3.0-or-later. */
@file:OptIn(net.ccbluex.agent.InternalAgentApi::class)
package org.polyfrost.polyplus.client.admin

import net.minecraft.client.Minecraft
import net.minecraft.network.Connection
import org.badlion.client.AdminFeatures
import org.polyfrost.polyplus.client.PolyPlusConfig
import org.polyfrost.polyplus.client.admin.aiming.AimRotation
import org.polyfrost.polyplus.client.admin.combat.NativeTargetSelector
import org.polyfrost.polyplus.client.admin.inventory.AdminHotbar
import org.polyfrost.polyplus.client.admin.inventory.AutoToolPlatform
import org.polyfrost.polyplus.client.admin.scaffold.*
import org.polyfrost.polyplus.client.admin.tickbase.TickBaseForecast
import org.polyfrost.polyplus.client.admin.timing.AdminTimer
import org.polyfrost.polyplus.client.admin.timing.TimerLedger
import org.polyfrost.polyplus.client.admin.tpaura.NativeRouteWorld
import org.polyfrost.polyplus.client.admin.simulation.SimulationScope
import org.polyfrost.polyplus.client.utils.ClientPlatform
import net.ccbluex.agent.math.BlockPos as AgentPos
import net.ccbluex.agent.math.Vec3 as AgentVec
import net.ccbluex.agent.math.AABB as AgentBox
//? if > 1.8.9 {
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket
import net.minecraft.world.InteractionHand
import net.minecraft.world.item.BlockItem
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.context.BlockPlaceContext
import net.minecraft.world.level.ClipContext
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.HitResult
import net.minecraft.world.phys.Vec3
//?} else {
/*import net.minecraft.util.math.BlockPos
import net.minecraft.util.math.Direction
import net.minecraft.util.math.Vec3d as Vec3
import net.minecraft.item.BlockItem
import net.minecraft.item.ItemStack
import net.minecraft.block.FallingBlock
import net.minecraft.network.packet.Packet
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket as ServerboundMovePlayerPacket
import net.minecraft.network.packet.c2s.play.PlayerMovementActionC2SPacket
*///?}

object ScaffoldOptions {
    private val options=AdminJsonOptions(ScaffoldSettings::class.java,::ScaffoldSettings,ScaffoldSettings::validate,
        {PolyPlusConfig.adminScaffoldJson},{PolyPlusConfig.adminScaffoldJson=it})
    fun snapshot()=options.snapshot();fun draft()=options.draft();fun save(value:ScaffoldSettings)=options.save(value)
}
object AdminScaffold {
    @Volatile var enabled=false;private set
    internal val engine=ScaffoldEngine()
    private var world:Any?=null;private var connection:Connection?=null;private var player:Any?=null
    private val mc get()=Minecraft.getInstance()
    private var terrain:NativeRouteWorld?=null
    private val blocks=HashMap<AgentPos,ScaffoldBlock?>()
    private var initialized=false;private var lastSprint:Boolean?=null
    private val provider=TimerLedger.Provider {active()}
    private val queue=ArrayDeque<Packet<*>>();private var pulseAt=0L;private var pulseTime=0L
    private val replay=ThreadLocal.withInitial {false}
    private val bypass=ThreadLocal.withInitial {false}
    internal val placements=ArrayDeque<Pair<AgentPos,Long>>()
    private fun nativeConnection():Connection?=
        //? if > 1.8.9
        mc.connection?.connection
        //? if = 1.8.9
        //mc.networkHandler?.connection
    private var installed=false
    fun initialize() {
        if(installed)return;installed=true
        AdminTimer.register(object:AdminTimer.Participant {
            override fun running()=active()
            override fun worldChanged(){engine.reset();initialized=false}
            override fun revoked(){if(enabled)reset()}
            override fun beforePackets()=Unit
            override fun resumeTick()=Unit
            override fun tick()=Unit
            override fun beforePlayerTick()=Unit
            override fun afterPlayerTick()=Unit
            override fun received(packet:Any)=Unit
        })
    }
    fun active()=enabled&&AdminFeatures.enabled("scaffold")&&mc.player!=null&&world===AutoToolPlatform.world()&&connection===nativeConnection()&&player===mc.player&&!AdminTpAura.visible()
    @JvmStatic fun setEnabled(value:Boolean) {
        if(!value||!AdminFeatures.enabled("scaffold")){reset();return}
        reset();if(mc.player==null||AutoToolPlatform.world()==null)return
        world=AutoToolPlatform.world();connection=nativeConnection();player=mc.player;enabled=true
    }
    fun reset() {
        if(world===AutoToolPlatform.world()&&connection===nativeConnection())flush() else queue.clear()
        if(enabled) {
            val o=ScaffoldOptions.snapshot()
            if(o.strafe&&o.strafeHypixel)mc.player?.let {p->val v=TickBaseForecast.motion(p);Context().motion(AgentVec(v.x*.5,v.y,v.z*.5))}
        }
        enabled=false;AdminHotbar.reset(this);AdminTimer.ledger.release(provider);engine.reset();terrain=null;blocks.clear();placements.clear()
        world=null;connection=null;player=null;initialized=false;lastSprint=null;pulseTime=0;pulseAt=0
    }
    fun tickStart() {
        if(!enabled)return
        if(!active()) {if(AdminTpAura.visible()&&AdminFeatures.enabled("scaffold")&&world===AutoToolPlatform.world()){flush();AdminHotbar.reset(this);AdminTimer.ledger.release(provider);return};reset();return}
        blocks.clear();terrain=NativeRouteWorld()
        val o=ScaffoldOptions.snapshot();val c=Context()
        if(!initialized){engine.enable(c.frame(),o);initialized=true}
        val now=System.nanoTime()/1_000_000
        if(!o.blink||now-pulseAt>=pulseTime)flush()
        if(ClientPlatform.currentScreen()!=null&&!o.considerInventory)return
        engine.tick(c,o)
    }
    fun tickEnd() {
        if(!active()||!initialized)return
        val o=ScaffoldOptions.snapshot();if(ClientPlatform.currentScreen()!=null&&!o.considerInventory)return
        engine.end(Context(),o)
    }
    @JvmStatic fun inputAllowed()=active()&&initialized&&!SimulationScope.active()&&ClientPlatform.currentScreen()==null
    @JvmStatic fun input(keys:ScaffoldKeys):ScaffoldKeys {
        if(!active()||!initialized||SimulationScope.active()||ClientPlatform.currentScreen()!=null)return keys
        return engine.input(Context(),ScaffoldOptions.snapshot(),keys)
    }
    @JvmStatic fun safeWalk():Boolean=active()&&initialized&&!SimulationScope.active()&&engine.safeWalk(ScaffoldOptions.snapshot(),Context().frame(),Context())
    fun rotation()=if(active())engine.desired else null
    fun correction()=ScaffoldOptions.snapshot().rotations.movementCorrection
    @JvmStatic fun rewrite(packet:Any):Any {
        if(!active()||bypass.get()||replay.get()||packet !is ServerboundMovePlayerPacket)return packet
        val r=engine.desired?:return packet;val p=mc.player?:return packet
        if(correction()=="ChangeLook") {
            //? if > 1.8.9
            run {p.yRot=r.yaw;p.xRot=r.pitch}
            //? if = 1.8.9
            //p.yaw=r.yaw;p.pitch=r.pitch
        }
        //? if >= 1.21.10 {
        if(!packet.hasPosition())return ServerboundMovePlayerPacket.Rot(r.yaw,r.pitch,packet.isOnGround,packet.horizontalCollision())
        val shift=if(engine.towering&&ScaffoldOptions.snapshot().tower=="Vulcan-2.8.8"&&!Context().frame().keys.moving&&AutoToolPlatform.tickNumber()%2==0).1 else 0.0
        return ServerboundMovePlayerPacket.PosRot(packet.getX(p.x)+shift,packet.getY(p.y),packet.getZ(p.z)+shift,r.yaw,r.pitch,packet.isOnGround,packet.horizontalCollision())
        //?} else if > 1.8.9 {
        /*if(!packet.hasPosition())return ServerboundMovePlayerPacket.Rot(r.yaw,r.pitch,packet.isOnGround)
        return ServerboundMovePlayerPacket.PosRot(packet.getX(p.x),packet.getY(p.y),packet.getZ(p.z),r.yaw,r.pitch,packet.isOnGround)
        *///?} else {
        /*if(!packet.hasPos())return ServerboundMovePlayerPacket.Angles(r.yaw,r.pitch,packet.onGround)
        val shift=if(engine.towering&&ScaffoldOptions.snapshot().tower=="Vulcan-2.8.8"&&!Context().frame().keys.moving&&AutoToolPlatform.tickNumber()%2==0).1 else 0.0
        return ServerboundMovePlayerPacket.PositionAndAngles(packet.x+shift,packet.minY,packet.z+shift,r.yaw,r.pitch,packet.onGround)
        *///?}
    }
    @JvmStatic fun buffer(conn:Connection,packet:Any):Boolean {
        if(replay.get()||!active()||conn!==connection||packet !is Packet<*>)return false
        val o=ScaffoldOptions.snapshot();val now=System.nanoTime()/1_000_000
        if(!o.blink){flush();return false}
        val f=Context().frame();val place=packet.javaClass.simpleName.contains("UseItemOn")||packet.javaClass.simpleName.contains("PlayerInteractBlock")
        val force=o.blinkFlushOn.any {when(it){"Place"->place;"Towering"->engine.towering;"Sneaking"->f.keys.sneak;"NotSneaking"->!f.keys.sneak;"OnGround"->f.ground;"InAir"->!f.ground;else->false}}
        if(now-pulseAt>=pulseTime||force||queue.size>=2048){flush();pulseAt=now;return false}
        queue+=packet;return true
    }
    private fun flush() {
        val conn=connection?:run {queue.clear();return}
        if(conn!==nativeConnection()||world!==AutoToolPlatform.world()){queue.clear();return}
        replay.set(true)
        try{while(queue.isNotEmpty())conn.send(queue.removeFirst())}finally{replay.set(false)}
    }
    private fun AgentPos.native()=BlockPos(x,y,z)
    private fun native(p:BlockPos)=AgentPos(p.x,p.y,p.z)
    private fun hit(t:ScaffoldTarget)=
        //? if > 1.8.9
        BlockHitResult(Vec3(t.point.x,t.point.y,t.point.z),Direction.entries[t.face.ordinal],t.clicked.native(),false)
        //? if = 1.8.9
        //Vec3(t.point.x,t.point.y,t.point.z)
    private class Context:ScaffoldContext {
        override fun frame():ScaffoldFrame {
            val p=mc.player!!;val pos=NativeTargetSelector.position(p);val v=TickBaseForecast.motion(p);val keys=mc.options
            //? if > 1.8.9 {
            val input=ScaffoldKeys(keys.keyUp.isDown,keys.keyDown.isDown,keys.keyLeft.isDown,keys.keyRight.isDown,keys.keyJump.isDown,keys.keyShift.isDown,keys.keySprint.isDown||p.isSprinting)
            val ground=p.onGround();val flying=p.abilities.flying
            val height=p.getEyeHeight(p.pose)
            //?} else {
            /*val input=ScaffoldKeys(keys.forwardKey.isPressed,keys.backKey.isPressed,keys.leftKey.isPressed,keys.rightKey.isPressed,keys.jumpKey.isPressed,keys.sneakKey.isPressed,keys.sprintKey.isPressed||p.isSprinting)
            val ground=p.onGround;val flying=p.abilities.flying;val height=p.getEyeHeight()
            *///?}
            return ScaffoldFrame(AgentVec(pos.x,pos.y,pos.z),AgentVec(v.x,v.y,v.z),height,NativeTargetSelector.rotation(),ground,flying,input,AutoToolPlatform.tickNumber(),System.nanoTime()/1_000_000)
        }
        override fun block(pos:AgentPos):ScaffoldBlock?=blocks.getOrPut(pos) {
            val level=terrain?:return@getOrPut null
            if(!level.isKnown(pos.x,pos.y,pos.z))return@getOrPut null
            val state=level.getBlockState(pos)
            val collision=state.getCollisionShape(level,pos).toAabbs();val outline=state.getShape(level,pos).toAabbs()
            val native=AutoToolPlatform.state(pos.native())?:return@getOrPut null
            val replaceable=
                //? if > 1.8.9
                native.canBeReplaced()
                //? if = 1.8.9
                //native.block.canBeReplaced(mc.world,pos.native())
            ScaffoldBlock(collision,outline,replaceable)
        }
        override fun stacks(options:ScaffoldSettings):List<ScaffoldStack> {
            val real=AdminHotbar.realSlot();val slots=if(options.autoBlock)(0..8).toList() else listOf(real)
            val all=slots.mapNotNull {slot->AutoToolPlatform.stack(slot)?.let {stack(slot,it,options)}}.toMutableList()
            //? if > 1.8.9
            stack(40,mc.player!!.offhandItem,options)?.let(all::add)
            return all
        }
        private fun stack(slot:Int,stack:ItemStack,o:ScaffoldSettings):ScaffoldStack? {
            if(AutoToolPlatform.empty(stack))return null
            val item=stack.item as? BlockItem?:return null;val block=item.block
            //? if > 1.8.9 {
            val state=block.defaultBlockState();val id=BuiltInRegistries.BLOCK.getKey(block).toString();val count=stack.count
            if(block is net.minecraft.world.level.block.FallingBlock||!state.entityCanStandOnFace(mc.level!!,mc.player!!.blockPosition(),mc.player!!,Direction.UP))return null
            val full=state.isCollisionShapeFullBlock(mc.level!!,mc.player!!.blockPosition());val solid=state.isSolid
            val walk=block.friction<=.6f&&block.speedFactor>=1f&&block.jumpFactor>=1f
            val favorable=walk&&full&&!state.hasBlockEntity()&&id !in o.unfavorable.split(',').map {it.trim()}
            val hardness=state.getDestroySpeed(mc.level!!,mc.player!!.blockPosition())
            //?} else {
            /*val state=block.defaultState();var id=AutoToolPlatform.id(state);if(id=="minecraft:web")id="minecraft:cobweb";if(id=="minecraft:portal")id="minecraft:nether_portal"
            if(block is FallingBlock||!block.isSolid)return null
            val count=stack.size;val full=block.isCube;val solid=block.isSolid;val walk=block.slipperiness<=.6f&&id !in listOf("minecraft:soul_sand","minecraft:slime")
            val favorable=walk&&full&&!block.hasBlockEntity()&&id !in o.unfavorable.split(',').map {it.trim()}
            val hardness=block.getMiningTime(mc.world,mc.player!!.commandSourceBlockPos)
            *///?}
            if(id in o.disallowed.split(',').map {it.trim()})return null
            return ScaffoldStack(slot,count,id,favorable,solid,full,walk,hardness,slot==40)
        }
        override fun placementAllowed(stack:ScaffoldStack,target:ScaffoldTarget):Boolean {
            val p=mc.player?:return false
            //? if > 1.8.9 {
            val hand=if(stack.offhand)InteractionHand.OFF_HAND else InteractionHand.MAIN_HAND
            val native=if(stack.offhand)p.offhandItem else AutoToolPlatform.stack(stack.slot)?:return false
            val item=native.item as? BlockItem?:return false
            val context=item.updatePlacementContext(BlockPlaceContext(p,hand,native,hit(target)))?:return false
            if(context.clickedPos!=target.placed.native()||!context.canPlace())return false
            return (item as NativeBlockPlacementAccess).`badlion$placementState`(context)!=null
            //?} else {
            /*val native=AutoToolPlatform.stack(stack.slot)?:return false
            val clicked=target.clicked.native();val state=AutoToolPlatform.state(clicked)?:return false
            val actual=if(state.block.canBeReplaced(mc.world,clicked))clicked else clicked.offset(Direction.values()[target.face.ordinal])
            if(actual!=target.placed.native())return false
            return (native.item as? BlockItem)?.onPlace(mc.world,target.clicked.native(),Direction.values()[target.face.ordinal],p,native)==true
            *///?}
        }
        override fun ray(rotation:AimRotation):ScaffoldTarget? {
            val f=frame();val from=Vec3(f.pos.x,f.pos.y+f.eyeHeight,f.pos.z);val d=rotation.direction();val end=Vec3(from.x+d.x*4.5,from.y+d.y*4.5,from.z+d.z*4.5)
            //? if > 1.8.9 {
            val hit=mc.level?.clip(ClipContext(from,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,mc.player!!))?:return null
            if(hit.type!=HitResult.Type.BLOCK)return null
            return ScaffoldTarget(native(hit.blockPos.relative(hit.direction)),native(hit.blockPos),net.ccbluex.agent.math.Direction.entries[hit.direction.ordinal],AgentVec(hit.location.x,hit.location.y,hit.location.z),rotation)
            //?} else {
            /*val hit=mc.world?.rayTrace(from,end,false,false,true)?:return null
            if(hit.type!=net.minecraft.world.HitResult.Type.BLOCK)return null
            return ScaffoldTarget(native(hit.pos.offset(hit.face)),native(hit.pos),net.ccbluex.agent.math.Direction.entries[hit.face.ordinal],AgentVec(hit.facePos.x,hit.facePos.y,hit.facePos.z),rotation)
            *///?}
        }
        override fun select(slot:Int,resetDelay:Int)=AdminHotbar.select(AdminScaffold,slot,resetDelay)
        override fun place(stack:ScaffoldStack,target:ScaffoldTarget,rotation:AimRotation,snap:Boolean,swing:Boolean):Boolean {
            if(!active()||!placementAllowed(stack,target))return false
            val p=mc.player?:return false
            fun sendRotation(r:AimRotation) {
                bypass.set(true)
                try {
                    //? if >= 1.21.10
                    connection?.send(ServerboundMovePlayerPacket.Rot(r.yaw,r.pitch,p.onGround(),p.horizontalCollision))
                    //? if > 1.8.9 && < 1.21.10
                    //connection?.send(ServerboundMovePlayerPacket.Rot(r.yaw,r.pitch,p.onGround()))
                    //? if = 1.8.9
                    //connection?.send(ServerboundMovePlayerPacket.Angles(r.yaw,r.pitch,p.onGround))
                }finally{bypass.set(false)}
            }
            if(snap)sendRotation(rotation)
            //? if > 1.8.9 {
            val hand=if(stack.offhand)InteractionHand.OFF_HAND else InteractionHand.MAIN_HAND
            val result=mc.gameMode?.useItemOn(p,hand,hit(target))?:return false
            if(result.consumesAction()&&swing) {
                //? if >= 26.3
                p.swing(hand,net.minecraft.world.item.component.SwingAnimation.DEFAULT,false)
                //? if < 26.3
                //p.swing(hand)
            }
            if(snap&&ScaffoldOptions.snapshot().rotationTiming=="OnTick")sendRotation(NativeTargetSelector.rotation())
            return result.consumesAction()
            //?} else {
            /*val native=AutoToolPlatform.stack(stack.slot)?:return false
            val placed=mc.interactionManager?.useBlock(p,mc.world,native,target.clicked.native(),Direction.values()[target.face.ordinal],hit(target))==true
            if(placed&&swing)p.swingArm()
            if(snap&&ScaffoldOptions.snapshot().rotationTiming=="OnTick")sendRotation(NativeTargetSelector.rotation())
            return placed
            *///?}
        }
        override fun motion(value:AgentVec) {val p=mc.player?:return
            //? if > 1.8.9
            p.setDeltaMovement(value.x,value.y,value.z)
            //? if = 1.8.9
            //p.velocityX=value.x;p.velocityY=value.y;p.velocityZ=value.z
        }
        override fun positionY(y:Double) {val p=mc.player?:return
            //? if > 1.8.9
            p.setPos(p.x,y,p.z)
            //? if = 1.8.9
            //p.setPosition(p.x,y,p.z)
        }
        override fun timer(speed:Float,priority:Int){AdminTimer.ledger.requestSpeed(provider,speed,priority)}
        override fun sprint(value:Boolean){mc.player?.isSprinting=value}
        override fun serverSprint(value:Boolean) {val p=mc.player?:return;if(lastSprint==value)return;lastSprint=value
            //? if > 1.8.9
            connection?.send(ServerboundPlayerCommandPacket(p,if(value)ServerboundPlayerCommandPacket.Action.START_SPRINTING else ServerboundPlayerCommandPacket.Action.STOP_SPRINTING))
            //? if = 1.8.9
            //connection?.send(PlayerMovementActionC2SPacket(p,if(value)PlayerMovementActionC2SPacket.Action.START_SPRINTING else PlayerMovementActionC2SPacket.Action.STOP_SPRINTING))
        }
        override fun placed(pos:AgentPos,now:Long) {
            placements+=pos to now;if(placements.size>128)placements.removeFirst()
            val o=ScaffoldOptions.snapshot();pulseTime=kotlin.random.Random.nextInt(o.blinkTimeMin,o.blinkTimeMax+1).toLong()
        }
    }
}
