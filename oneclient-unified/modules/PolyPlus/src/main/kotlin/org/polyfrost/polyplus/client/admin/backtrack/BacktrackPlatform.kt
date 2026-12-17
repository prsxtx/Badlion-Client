/* TrackedEntityPosition and BlinkManager packet classification, LiquidBounce 0.43.0.
 * CCBlueX (c) 2015 - 2026; GPL-3.0-or-later. Native mapping adapters.
 */
package org.polyfrost.polyplus.client.admin.backtrack

import net.minecraft.client.Minecraft
import net.minecraft.network.Connection
import org.polyfrost.polyplus.client.admin.aiming.AimVector
import org.polyfrost.polyplus.client.admin.combat.AdminTargets
import org.polyfrost.polyplus.client.admin.combat.NativeTargetSelector
//? if > 1.8.9 {
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.game.*
import net.minecraft.network.protocol.common.ClientboundDisconnectPacket
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.phys.Vec3
//?} else {
/*import net.minecraft.network.packet.Packet
import net.minecraft.network.packet.s2c.play.EntityMoveS2CPacket as ClientboundMoveEntityPacket
import net.minecraft.network.packet.s2c.play.EntityTeleportS2CPacket as ClientboundTeleportEntityPacket
import net.minecraft.network.packet.s2c.play.PlayerMoveS2CPacket as ClientboundPlayerPositionPacket
import net.minecraft.network.packet.s2c.play.PlayerHealthS2CPacket as ClientboundSetHealthPacket
import net.minecraft.network.packet.s2c.play.SoundEventS2CPacket as ClientboundSoundPacket
import net.minecraft.network.packet.s2c.play.ChatMessageS2CPacket as ClientboundSystemChatPacket
import net.minecraft.network.packet.s2c.play.DisconnectS2CPacket as ClientboundDisconnectPacket
import net.minecraft.network.packet.s2c.play.LoginS2CPacket as ClientboundLoginPacket
import net.minecraft.network.packet.s2c.play.PlayerRespawnS2CPacket as ClientboundRespawnPacket
import net.minecraft.entity.Entity
import net.minecraft.entity.living.LivingEntity
*///?}

internal object BacktrackPlatform {
    fun connection(): Connection? {
        //? if > 1.8.9
        return Minecraft.getInstance().connection?.connection
        //? if = 1.8.9
        //return Minecraft.getInstance().networkHandler?.connection
    }
    fun listener(connection: Connection): Any? {
        //? if > 1.8.9
        return connection.packetListener
        //? if = 1.8.9
        //return connection.listener
    }
    fun snapshot(entity: Entity): BacktrackState.Target {
        val position=NativeTargetSelector.position(entity)
        //? if > 1.8.9 {
        val base=entity.positionCodec.base
        val server=AimVector(base.x,base.y,base.z)
        val id=entity.id;val hurt=(entity as? LivingEntity)?.hurtTime?:0
        //?} else {
        /*val server=AimVector(entity.lastKnownX/32.0,entity.lastKnownY/32.0,entity.lastKnownZ/32.0)
        val id=entity.networkId;val hurt=(entity as? LivingEntity)?.damagedTimer?:0
        *///?}
        return BacktrackState.Target(id,position,server,NativeTargetSelector.box(entity),AdminTargets.accepts(entity),entity.isAlive,hurt)
    }
    fun entity(id: Int): Entity? {
        //? if > 1.8.9
        return Minecraft.getInstance().level?.getEntity(id)
        //? if = 1.8.9
        //return Minecraft.getInstance().world?.getEntity(id)
    }
    fun pass(packet: Packet<*>): Boolean {
        if(packet is ClientboundSystemChatPacket)return true
        if(packet !is ClientboundSoundPacket)return false
        //? if > 1.8.9
        return packet.sound.value()==SoundEvents.PLAYER_HURT
        //? if = 1.8.9
        //return packet.sound=="game.player.hurt"
    }
    fun flush(packet: Packet<*>)=packet is ClientboundPlayerPositionPacket||packet is ClientboundDisconnectPacket||
        packet is ClientboundLoginPacket||packet is ClientboundRespawnPacket||packet is ClientboundSetHealthPacket&&packet.health<=0

    fun position(packet: Packet<*>,targetId: Int,base: AimVector): AimVector? {
        if(packet is ClientboundMoveEntityPacket&&(packet as AdminEntityIdAccess).`badlion$entityId`()==targetId) {
            //? if > 1.8.9 {
            val codec=VecDeltaCodec().apply {setBase(Vec3(base.x,base.y,base.z))}
            //? if >= 26.3 {
            val position=packet.positionDelta.decode(codec).endPosition()
            //?} else {
            /*val position=codec.decode(packet.xa.toLong(),packet.ya.toLong(),packet.za.toLong())
            *///?}
            return AimVector(position.x,position.y,position.z)
            //?} else {
            /*fun axis(original: Double,delta: Byte)=if(delta==0.toByte())original else (kotlin.math.floor(original*32).toInt()+delta)/32.0
            return AimVector(axis(base.x,packet.dx),axis(base.y,packet.dy),axis(base.z,packet.dz))
            *///?}
        }
        if(packet is ClientboundTeleportEntityPacket&&(packet as AdminEntityIdAccess).`badlion$entityId`()==targetId) {
            //? if >= 1.21.10 {
            val p=packet.change().position()
            return AimVector(p.x,p.y,p.z)
            //?} elif > 1.8.9 {
            /*return AimVector(packet.x,packet.y,packet.z)
            *///?} else {
            /*return AimVector(packet.x/32.0,packet.y/32.0,packet.z/32.0)
            *///?}
        }
        //? if >= 1.21.10 {
        if(packet is ClientboundEntityPositionSyncPacket&&packet.id()==targetId) {
            //? if >= 26.3 {
            val p=packet.position().endPosition()
            //?} else {
            /*val p=packet.values().position()
            *///?}
            return AimVector(p.x,p.y,p.z)
        }
        //?}
        return null
    }
}
