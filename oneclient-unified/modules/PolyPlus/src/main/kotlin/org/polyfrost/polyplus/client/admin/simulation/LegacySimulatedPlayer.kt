/* Minecraft Agent's vanilla-player simulation adapted to native 1.8.9 movement.
 * Copyright (c) 2026 CCBlueX. SPDX-License-Identifier: GPL-3.0-or-later.
 */
package org.polyfrost.polyplus.client.admin.simulation

//? if = 1.8.9 {
/*import net.minecraft.client.Minecraft
import net.minecraft.entity.living.player.PlayerEntity
import net.minecraft.entity.living.effect.StatusEffectInstance

data class SimulationKeys(val forward: Boolean = false, val backward: Boolean = false,
    val left: Boolean = false, val right: Boolean = false, val jump: Boolean = false,
    val shift: Boolean = false, val sprint: Boolean = false)

class SimulationInput(val keys: SimulationKeys, var forceStayOnGroundSurface: Boolean = false,
                      var ignoresEdgeBackOff: Boolean = false) {
    companion object {
        fun fromClient(jump: Boolean = false): SimulationInput {
            val mc = Minecraft.getInstance(); val keys = mc.options
            return SimulationInput(SimulationKeys(keys.forwardKey.isPressed, keys.backKey.isPressed,
                keys.leftKey.isPressed, keys.rightKey.isPressed, jump, keys.sneakKey.isPressed,
                keys.sprintKey.isPressed || mc.player?.isSprinting == true))
        }
    }
}

class NativeSimulatedPlayer private constructor(source: PlayerEntity, val input: SimulationInput) :
    PlayerEntity(source.world, source.gameProfile) {
    private val spectator = source.isSpectator
    private val usingItem = source.isUsingItem
    init {
        for (attribute in source.attributes.all) {
            val copy = attributes.get(attribute.attribute) ?: attributes.register(attribute.attribute)
            copy.base = attribute.base; copy.clearModifiers()
            attribute.modifiers.forEach(copy::addModifier)
        }
        source.statusEffects.forEach { addStatusEffect(StatusEffectInstance(it)) }
        for (slot in 0..35) inventory.setItem(slot, source.inventory.getItem(slot)?.copy())
        for (slot in source.inventory.armor.indices) inventory.armor[slot] = source.inventory.armor[slot]?.copy()
        abilities.flying = source.abilities.flying; abilities.canFly = source.abilities.canFly
        abilities.flySpeed = source.abilities.flySpeed; abilities.walkSpeed = source.abilities.walkSpeed
        abilities.creativeMode = source.abilities.creativeMode
        hungerManager.foodLevel = source.hungerManager.foodLevel
        copyPositionAndRotationFrom(source)
        velocityX = source.velocityX; velocityY = source.velocityY; velocityZ = source.velocityZ
        onGround = source.onGround; collidingHorizontally = source.collidingHorizontally
        collidingVertically = source.collidingVertically; fallDistance = source.fallDistance
        speedInAir = source.speedInAir; setSpeed(source.getSpeed())
        firstTick = false; inWater = source.isInWater; isSprinting = source.isSprinting
        (this as NativeLivingSimulationAccess).`badlion$jumpDelay`((source as NativeLivingSimulationAccess).`badlion$jumpDelay`())
    }
    override fun tick() { SimulationScope.run { super.tick() } }
    override fun mobTick() {
        val keys = input.keys
        sidewaysSpeed = if (keys.left == keys.right) 0f else if (keys.left) 1f else -1f
        forwardSpeed = if (keys.forward == keys.backward) 0f else if (keys.forward) 1f else -1f
        if (keys.shift) { sidewaysSpeed *= 0.3f; forwardSpeed *= 0.3f }
        if (usingItem) { sidewaysSpeed *= 0.2f; forwardSpeed *= 0.2f }
        jumping = keys.jump
        if (keys.sprint && forwardSpeed >= 0.8f && !usingItem && !keys.shift && (hungerManager.foodLevel > 6 || abilities.canFly)) isSprinting = true
        if (forwardSpeed < 0.8f || collidingHorizontally || hungerManager.foodLevel <= 6 && !abilities.canFly) isSprinting = false
        super.mobTick()
    }
    override fun isSneaking() = input.keys.shift
    override fun isSpectator() = spectator
    override fun isLocal() = true
    override fun isLocallyControlled() = true
    override fun pushAwayCollidingEntities() {}
    override fun playSound(sound: String, volume: Float, pitch: Float) {}
    companion object {
        @JvmStatic fun fromPlayer(source: PlayerEntity, input: SimulationInput, continuesTick: Boolean) = NativeSimulatedPlayer(source, input)
    }
}
*///?}
