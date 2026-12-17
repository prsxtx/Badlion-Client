/* SimulatedInput / SimulationHooks adapted from Minecraft Agent, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin.simulation

//? if > 1.8.9 {
import net.minecraft.client.Minecraft
import net.minecraft.world.entity.MoverType
import net.minecraft.world.phys.Vec2
import net.minecraft.world.phys.Vec3

data class SimulationKeys(val forward: Boolean = false, val backward: Boolean = false,
    val left: Boolean = false, val right: Boolean = false, val jump: Boolean = false,
    val shift: Boolean = false, val sprint: Boolean = false)

class SimulationInput(val keys: SimulationKeys, var forceStayOnGroundSurface: Boolean = false,
                      var ignoresEdgeBackOff: Boolean = false) {
    val moveVector: Vec2 = Vec2(impulse(keys.left, keys.right), impulse(keys.forward, keys.backward))
        //? if >= 1.21.10
        .normalized()
    fun hasForwardImpulse() = moveVector.y > 1.0E-5f
    companion object {
        private fun impulse(positive: Boolean, negative: Boolean) = if (positive == negative) 0f else if (positive) 1f else -1f
        fun fromClient(jump: Boolean = false): SimulationInput {
            val mc = Minecraft.getInstance()
            val keys = mc.options
            return SimulationInput(SimulationKeys(keys.keyUp.isDown, keys.keyDown.isDown,
                keys.keyLeft.isDown, keys.keyRight.isDown, jump, keys.keyShift.isDown,
                keys.keySprint.isDown || mc.player?.isSprinting == true))
        }
    }
}

interface SimulationHooks {
    fun itemUseMultiplier(multiplier: Float) = Vec2(multiplier, multiplier)
    fun sneakingSpeed(speed: Double) = speed
    fun move(type: MoverType, movement: Vec3) = movement
    fun slowedByItemUse() = true
    fun isStayingOnGroundSurface() = false
    companion object { @JvmField val VANILLA = object : SimulationHooks {} }
}
//?}
