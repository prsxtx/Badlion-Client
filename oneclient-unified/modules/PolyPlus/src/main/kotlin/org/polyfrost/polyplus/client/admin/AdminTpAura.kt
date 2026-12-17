/* ModuleTpAura native host. CCBlueX, GPL-3.0-or-later. */
@file:OptIn(net.ccbluex.agent.InternalAgentApi::class)
package org.polyfrost.polyplus.client.admin

import net.minecraft.client.Minecraft
import org.badlion.client.AdminFeatures
import org.polyfrost.polyplus.client.PolyPlusConfig
import org.polyfrost.polyplus.client.admin.aiming.*
import org.polyfrost.polyplus.client.admin.clicking.AttackClicker
import org.polyfrost.polyplus.client.admin.combat.*
import org.polyfrost.polyplus.client.admin.inventory.AutoToolPlatform
import org.polyfrost.polyplus.client.admin.tpaura.*
import org.polyfrost.polyplus.client.admin.tickbase.TickBaseForecast
import org.polyfrost.polyplus.client.utils.ClientPlatform
import net.ccbluex.agent.math.AABB
import net.ccbluex.agent.pathfinder.terrain.Terrain
import net.ccbluex.agent.pathfinder.terrain.reachPositions
import java.nio.file.Files
import java.util.Locale
//? if > 1.8.9 {
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.InteractionHand
import net.minecraft.world.phys.Vec3
import net.minecraft.world.phys.HitResult
import net.minecraft.world.level.ClipContext
import net.minecraft.network.protocol.game.*
//?} else {
/*import net.minecraft.entity.living.LivingEntity
import net.minecraft.util.math.Vec3d as Vec3
import net.minecraft.world.HitResult
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket as ServerboundMovePlayerPacket
import net.minecraft.network.packet.s2c.play.PlayerMoveS2CPacket as ClientboundPlayerPositionPacket
import net.minecraft.network.packet.s2c.play.BlockUpdateS2CPacket
import net.minecraft.network.packet.s2c.play.BlocksUpdateS2CPacket
import net.minecraft.network.packet.s2c.play.WorldChunkS2CPacket
import net.minecraft.network.packet.s2c.play.WorldChunksS2CPacket
*///?}

class TpAuraSettings {
    var combat=TpAuraCoreOptions()
    var clicker=AttackClicker.Options()
    var rotations=PrivateRotationOptions()
    var render=RouteRenderOptions()
    fun validate(){combat.validate();clicker.validate();rotations.validate();render.validate()}
}
object TpAuraOptions {
    private val options=AdminJsonOptions(TpAuraSettings::class.java,::TpAuraSettings,TpAuraSettings::validate,
        {PolyPlusConfig.adminTpAuraJson},{PolyPlusConfig.adminTpAuraJson=it})
    fun snapshot()=options.snapshot()
    fun draft()=options.draft()
    fun save(value: TpAuraSettings)=options.save(value)
}

object AdminTpAura {
    @Volatile var enabled=false;private set
    private val engine=TpAuraEngine<LivingEntity>()
    internal val view=NativeRouteView()
    private val mc get()=Minecraft.getInstance()
    private val rotations=PrivateRotations()
    private var desired: AimRotation?=null
    private var sent: AimRotation?=null
    private var contextWorld: Any?=null
    private var contextConnection: Any?=null
    private var initialized=false
    private var resetTicks=0
    private val clicker=AttackClicker()
    private val bypass=ThreadLocal.withInitial {false}
    private val models=HashMap<String,CombatRotationModel?>()
    internal val trip=AgentTeleportTrip(object:TeleportBody {
        override val world get()=AutoToolPlatform.world()
        override val position get()=mc.player?.let(NativeTargetSelector::position)?:AimVector.ZERO
        override val onGround: Boolean
            //? if > 1.8.9
            get()=mc.player?.onGround()==true
            //? if = 1.8.9
            //get()=mc.player?.onGround==true
        override val riding: Boolean
            //? if > 1.8.9
            get()=mc.player?.isPassenger==true
            //? if = 1.8.9
            //get()=mc.player?.vehicle!=null
        override fun send(position: AimVector,onGround: Boolean) {
            val connection=connection()?:return
            val rotation=desired?:sent?:NativeTargetSelector.rotation()
            bypass.set(true)
            try {connection.send(move(position,rotation,onGround))}finally{bypass.set(false)}
            sent=rotation
        }
        override fun land(position: AimVector) {
            val player=mc.player?:return
            //? if > 1.8.9 {
            player.setPos(position.x,position.y,position.z);player.setDeltaMovement(0.0,0.0,0.0);player.resetFallDistance()
            //?} else {
            /*player.setPosition(position.x,position.y,position.z);player.velocityX=0.0;player.velocityY=0.0;player.velocityZ=0.0;player.fallDistance=0f
            *///?}
        }
    },view)
    private fun connection()=
        //? if > 1.8.9
        mc.connection?.connection
        //? if = 1.8.9
        //mc.networkHandler?.connection
    fun active()=enabled&&AdminFeatures.enabled("tpaura")
    fun visible()=active()||trip.away
    @JvmStatic fun setEnabled(value: Boolean) {
        if(!value||!AdminFeatures.enabled("tpaura")){reset();return}
        reset();enabled=true;initialized=false
    }
    fun reset() {
        if(contextWorld===AutoToolPlatform.world())engine.disable(Context()) else trip.cancel()
        enabled=false;desired=null;sent=null;resetTicks=0;rotations.reset();view.clear();initialized=false
    }
    fun tickStart() {
        if(!active()){if(enabled)reset();return}
        if(mc.player==null)return
        val world=AutoToolPlatform.world();val connection=connection()
        if(contextWorld!==world||contextConnection!==connection) {
            trip.cancel();contextWorld=world;contextConnection=connection
            engine.worldChanged(Context());desired=null;sent=null;rotations.reset();initialized=false
        }
        val o=TpAuraOptions.snapshot();val now=System.nanoTime()/1_000_000
        if(!initialized){clicker.reset(now,o.clicker);initialized=true}
        clicker.beginTick(now,o.clicker,
            //? if > 1.8.9
            true,
            //? if = 1.8.9
            //false,
            CombatPlatform::cooldownProgress)
        val previous=desired
        desired=null
        if(ClientPlatform.currentScreen()!=null)return
        val c=Context();engine.tick(o.combat,c);engine.rotationUpdate(c)
        if(desired!=null)resetTicks=if(o.rotations.movementCorrection=="ChangeLook")1 else o.rotations.ticksUntilReset
        else if(previous!=null&&resetTicks-->0) {
            val camera=NativeTargetSelector.rotation();val current=sent?:previous
            if(current.distanceTo(camera)>o.rotations.resetThreshold)desired=rotations.process(o.rotations,current,camera,0.0,false,predict=::predict)
        }
    }
    fun tickEnd() {
        if(contextWorld!==AutoToolPlatform.world()||contextConnection!==connection()){trip.cancel();return}
        trip.tick()
    }
    @JvmStatic fun received(packet: Any) {
        if(!enabled&&!trip.away)return
        val setback=packet is ClientboundPlayerPositionPacket
        val change=
            //? if > 1.8.9
            packet is ClientboundBlockUpdatePacket||packet is ClientboundSectionBlocksUpdatePacket||packet is ClientboundLevelChunkWithLightPacket||packet is ClientboundForgetLevelChunkPacket
            //? if = 1.8.9
            //packet is BlockUpdateS2CPacket||packet is BlocksUpdateS2CPacket||packet is WorldChunkS2CPacket||packet is WorldChunksS2CPacket
        if(setback||change) {
            val world=contextWorld
            ClientPlatform.runOnMain {if(world===AutoToolPlatform.world()){if(setback)trip.setback() else trip.changed()}}
        }
    }
    @JvmStatic fun rewrite(packet: Any): Any {
        if(bypass.get()||packet !is ServerboundMovePlayerPacket||(!active()&&!trip.away))return packet
        val player=mc.player?:return packet
        if(contextWorld!==AutoToolPlatform.world()||contextConnection!==connection())return packet
        val nativeRotation=
            //? if > 1.8.9
            AimRotation(packet.getYRot(NativeTargetSelector.rotation().yaw),packet.getXRot(NativeTargetSelector.rotation().pitch))
            //? if = 1.8.9
            //if(packet.hasAngles())AimRotation(packet.yaw,packet.pitch) else NativeTargetSelector.rotation()
        val rotation=desired?:nativeRotation
        val pos=if(trip.away)trip.position else {
            //? if > 1.8.9
            AimVector(packet.getX(player.x),packet.getY(player.y),packet.getZ(player.z))
            //? if = 1.8.9
            //if(packet.hasPos())AimVector(packet.x,packet.minY,packet.z) else NativeTargetSelector.position(player)
        }
        val ground=if(trip.away)trip.sentGround else
            //? if > 1.8.9
            packet.isOnGround
            //? if = 1.8.9
            //packet.onGround
        sent=rotation
        if(!trip.away&&desired==null)return packet
        // Preserve a rotation-only packet: adding a position would alter the server's
        // per-tick movement allowance during an excursion.
        //? if >= 1.21.10
        if(!packet.hasPosition())return ServerboundMovePlayerPacket.Rot(rotation.yaw,rotation.pitch,ground,false)
        //? if > 1.8.9 && < 1.21.10
        //if(!packet.hasPosition())return ServerboundMovePlayerPacket.Rot(rotation.yaw,rotation.pitch,ground)
        //? if = 1.8.9
        //if(!packet.hasPos())return ServerboundMovePlayerPacket.Angles(rotation.yaw,rotation.pitch,ground)
        return move(pos,rotation,ground)
    }
    private fun move(pos: AimVector,r: AimRotation,ground: Boolean): ServerboundMovePlayerPacket {
        //? if >= 1.21.10
        return ServerboundMovePlayerPacket.PosRot(pos.x,pos.y,pos.z,r.yaw,r.pitch,ground,false)
        //? if > 1.8.9 && < 1.21.10
        //return ServerboundMovePlayerPacket.PosRot(pos.x,pos.y,pos.z,r.yaw,r.pitch,ground)
        //? if = 1.8.9
        //return ServerboundMovePlayerPacket.PositionAndAngles(pos.x,pos.y,pos.z,r.yaw,r.pitch,ground)
    }
    fun rotation()=desired
    fun reloadModels(){if(AdminFeatures.enabled("tpaura"))models.clear()}
    private fun predict(name: String,input: FloatArray): FloatArray? {
        if(!models.containsKey(name))models[name]=runCatching {
            val directory=
                //? if > 1.8.9
                mc.gameDirectory.toPath().resolve("config/badlion/models").resolve(name).normalize()
                //? if = 1.8.9
                //mc.gameDir.toPath().resolve("config/badlion/models").resolve(name).normalize()
            val file=if(Files.isDirectory(directory))Files.list(directory).use {paths->paths.filter {it.fileName.toString().matches(Regex("tf-\\d+\\.params"))}.sorted().reduce {_,b->b}.orElse(null)} else null
            val bytes=if(file!=null){require(Files.size(file)<=2_000_000);Files.readAllBytes(file)} else javaClass.getResourceAsStream("/assets/polyplus/admin-models/${name.lowercase(Locale.ROOT)}.params")?.use {it.readBytes()}?:error("Model not found")
            CombatRotationModel.read(bytes)
        }.getOrNull()
        return models[name]?.predict(input)
    }
    private class Context:TpAuraContext<LivingEntity> {
        override val trip get()=AdminTpAura.trip
        override val view get()=AdminTpAura.view
        private val player get()=mc.player!!
        override val playable get()=player.isAlive&&
            //? if > 1.8.9
            !player.isSpectator&&!player.isPassenger
            //? if = 1.8.9
            //!player.isSpectator&&player.vehicle==null
        override val interactionRange: Double get() {
            if(PolyPlusConfig.localReach&&PolyPlusConfig.localReachDistance.isFinite())return PolyPlusConfig.localReachDistance.toDouble().coerceIn(3.0,6.0)
            //? if > 1.8.9
            return player.entityInteractionRange()
            //? if = 1.8.9
            //return 3.0
        }
        override fun targets(range: Float,selector: TargetSelectorOptions)=NativeTargetSelector.targets(0f,range,selector)
        override fun entityId(target: LivingEntity)=
            //? if > 1.8.9
            target.id
            //? if = 1.8.9
            //target.networkId
        override fun validate(target: LivingEntity)=target in targets(TpAuraOptions.snapshot().combat.range,TpAuraOptions.snapshot().combat.target)
        private fun eyes(feet: AimVector)=feet+AimVector(0.0,NativeTargetSelector.eye().y-player.y,0.0)
        override fun inReach(feet: AimVector,target: LivingEntity,reach: Double)=eyes(feet).let {it.distanceToSqr(NativeTargetSelector.box(target).nearest(it))<=reach*reach}
        override fun attackPositions(target: LivingEntity,origin: AimVector,reach: Double): List<TpAuraGoal> {
            val box=NativeTargetSelector.box(target)
            // JVM initializes Terrain at NEW, before evaluating constructor arguments.
            // Define its sentinel states before the first reference to Terrain.
            val level=NativeRouteWorld()
            return Terrain(level).reachPositions(AABB(box.minX,box.minY,box.minZ,box.maxX,box.maxY,box.maxZ),reach,origin.agent()).map {TpAuraGoal(it.x,it.y,it.z)}
        }
        override fun willClickAt(ticks: Int)=clicker.willClickAt(ticks)
        override val clickTick get()=clicker.getClickAmount()>0
        override fun facing(feet: AimVector,target: LivingEntity): Boolean {
            val eyes=eyes(feet);val box=NativeTargetSelector.hitbox(target)
            if(box.contains(eyes))return true
            val hit=box.clip(eyes,eyes+(sent?:NativeTargetSelector.rotation()).direction()*interactionRange)?:return false
            return visible(eyes,hit)
        }
        override fun canAttackWithItem(): Boolean {
            //? if >= 1.21.11
            return !player.cannotAttackWithItem(player.mainHandItem,0)
            //? if < 1.21.11
            //return true
        }
        override fun click(target: LivingEntity)=clicker.click(CombatPlatform::missTime) {
            if(!active()||!validate(target))return@click false
            //? if > 1.8.9 {
            val motion=player.deltaMovement;val sprint=player.isSprinting
            mc.gameMode?.attack(player,target)
            //? if >= 26.3
            player.swing(InteractionHand.MAIN_HAND,net.minecraft.world.item.component.SwingAnimation.DEFAULT,false)
            //? if < 26.3
            //player.swing(InteractionHand.MAIN_HAND)
            if(sprint){player.setDeltaMovement(motion);player.isSprinting=true}
            //?} else {
            /*val x=player.velocityX;val z=player.velocityZ;val sprint=player.isSprinting
            mc.interactionManager?.attackEntity(player,target);player.swingArm()
            if(sprint){player.velocityX=x;player.velocityZ=z;player.isSprinting=true}
            *///?}
            true
        }>0
        override fun aim(target: LivingEntity,feet: AimVector) {
            val eyes=eyes(feet);val box=NativeTargetSelector.box(target)
            val point=raytraceAimBox(eyes,box,interactionRange-.1,0.0,box.center,::visible)?.rotation?:AimRotation.lookingAt(box.center,eyes)
            val o=TpAuraOptions.snapshot().rotations;val current=sent?:NativeTargetSelector.rotation()
            val movement=TickBaseForecast.motion(player);val targetMovement=TickBaseForecast.motion(target)
            val speed=(kotlin.math.hypot(movement.x,movement.z)+kotlin.math.hypot(targetMovement.x,targetMovement.z)).toFloat()
            val enemyEyes=target.getEyePosition(1f)
            val distance=NativeTargetSelector.box(player).nearest(AimVector(enemyEyes.x,enemyEyes.y,enemyEyes.z)).distanceToSqr(AimVector(enemyEyes.x,enemyEyes.y,enemyEyes.z))
            val realEyes=NativeTargetSelector.eye()
            val boxedDistance=kotlin.math.sqrt(distance)
            val crosshair=box.clip(realEyes,realEyes+current.direction()*maxOf(3.0,boxedDistance))!=null
            desired=rotations.process(o,current,point,if(o.mode=="Acceleration")boxedDistance else distance,crosshair,speed,::predict)
            if(o.movementCorrection=="ChangeLook") {
                //? if > 1.8.9
                player.yRot=desired!!.yaw;player.xRot=desired!!.pitch
                //? if = 1.8.9
                //player.yaw=desired!!.yaw;player.pitch=desired!!.pitch
            }
        }
        private fun visible(start: AimVector,end: AimVector): Boolean {
            val from=Vec3(start.x,start.y,start.z);val to=Vec3(end.x,end.y,end.z)
            //? if > 1.8.9
            return mc.level?.clip(ClipContext(from,to,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,player))?.type==HitResult.Type.MISS
            //? if = 1.8.9
            //return mc.world?.rayTrace(from,to)?.type!=HitResult.Type.BLOCK
        }
    }
}
