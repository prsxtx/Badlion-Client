/* Forecast / PositionExtrapolation / SimulatedInput.guess from Minecraft Agent.
 * CCBlueX (c) 2026, GPL-3.0-or-later. Native version adapters.
 */
package org.polyfrost.polyplus.client.admin.tickbase

import net.minecraft.client.Minecraft
import org.polyfrost.polyplus.client.admin.aiming.AimVector
import org.polyfrost.polyplus.client.admin.aiming.AimRotation
import org.polyfrost.polyplus.client.admin.combat.NativeTargetSelector
import org.polyfrost.polyplus.client.admin.simulation.*
import kotlin.math.abs
import kotlin.math.round
//? if > 1.8.9 {
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.player.Player
//?} else {
/*import net.minecraft.entity.Entity
import net.minecraft.entity.living.player.PlayerEntity as Player
*///?}

internal class TickBaseForecast(private val simulated: NativeSimulatedPlayer) {
    private val saved=ArrayList<TickSnapshot>().apply {add(snapshot())}
    private fun snapshot(): TickSnapshot {
        //? if > 1.8.9
        return TickSnapshot(NativeTargetSelector.position(simulated),simulated.onGround(),simulated.fallDistance.toDouble())
        //? if = 1.8.9
        //return TickSnapshot(NativeTargetSelector.position(simulated),simulated.onGround,simulated.fallDistance.toDouble())
    }
    fun at(tick: Int): TickSnapshot {
        val bounded=tick.coerceIn(0,1200)
        while(saved.size<=bounded){simulated.tick();saved+=snapshot()}
        return saved[bounded]
    }
    fun take(count: Int,offset: Int=0): List<TickSnapshot> {
        if(count<=0)return emptyList()
        at(count-1+offset)
        return saved.subList(offset,(count+offset).coerceAtMost(saved.size)).toList()
    }
    companion object {
        fun local(): TickBaseForecast? {
            val mc=Minecraft.getInstance();val player=mc.player?:return null
            //? if > 1.8.9
            val jump=mc.options.keyJump.isDown
            //? if = 1.8.9
            //val jump=mc.options.jumpKey.isPressed
            return TickBaseForecast(NativeSimulatedPlayer.fromPlayer(player,SimulationInput.fromClient(jump),false))
        }
        fun motion(entity: Entity): AimVector {
            //? if >= 26.3 {
            val old=entity.oldPosition();return NativeTargetSelector.position(entity)-AimVector(old.x,old.y,old.z)
            //?} elif > 1.8.9 {
            /*return NativeTargetSelector.position(entity)-AimVector(entity.xo,entity.yo,entity.zo)
            *///?} else {
            /*return NativeTargetSelector.position(entity)-AimVector(entity.prevX,entity.prevY,entity.prevZ)
            *///?}
        }
        fun other(player: Player): TickBaseForecast {
            val delta=motion(player);val speed=delta.x*delta.x+delta.z*delta.z
            //? if > 1.8.9 {
            val yaw=player.yRot;val ground=player.onGround();val shift=player.isShiftKeyDown
            //?} else {
            /*val yaw=player.yaw;val ground=player.onGround;val shift=player.isSneaking
            *///?}
            val angle=AimRotation.wrap(AimRotation.lookingAt(delta,AimVector.ZERO).yaw-AimRotation.wrap(yaw))
            val moved=speed>.05*.05;val ahead=abs(angle)
            val input=SimulationInput(SimulationKeys(moved&&ahead<70,moved&&ahead>110,moved&&angle< -20&&angle> -160,
                moved&&angle>20&&angle<160,!ground,shift,speed>=.121*.121))
            //? if > 1.8.9 {
            return TickBaseForecast(NativeSimulatedPlayer.fromOtherPlayer(player,input))
            //?} else {
            /*val simulated=NativeSimulatedPlayer.fromPlayer(player,input,false)
            simulated.velocityX=delta.x;simulated.velocityY=delta.y;simulated.velocityZ=delta.z
            return TickBaseForecast(simulated)
            *///?}
        }
        fun extrapolate(entity: Entity): (Double)->AimVector {
            if(entity is Player) {
                val forecast=other(entity)
                return {ticks->forecast.at(round(ticks.coerceAtMost(30.0)).toInt().coerceAtLeast(0)).pos}
            }
            val position=NativeTargetSelector.position(entity);val delta=motion(entity)
            return {ticks->position+delta*ticks}
        }
    }
}
