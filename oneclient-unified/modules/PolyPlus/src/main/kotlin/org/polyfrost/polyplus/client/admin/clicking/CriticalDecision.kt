/* CriticalsJump / CriticalsSelectionMode from LiquidBounce 0.43.0.
 * Copyright (c) 2015 - 2026 CCBlueX. SPDX-License-Identifier: GPL-3.0-or-later.
 */
package org.polyfrost.polyplus.client.admin.clicking

object CriticalDecision {
    data class State(val allowedIgnoringGround: Boolean, val onGround: Boolean, val jumping: Boolean,
                     val fallFlying: Boolean, val verticalMotion: Double, val jumpHeight: Double,
                     val fallDistance: Double, val cooldownProgress: Float, val cooldownDelay: Float,
                     val waitedCooldownTicks: Float, val serverTickSpeed: Double, val sprinting: Boolean,
                     val legacy: Boolean)

    fun ready(mode: String, state: State, landing: (ticks: Int, initialMotionY: Double) -> Int?): Boolean = when (mode) {
        "Ignore" -> true
        "Always" -> state.allowedIgnoringGround && !state.onGround && state.fallDistance > 0 &&
            state.cooldownProgress > 0.9f && (!state.sprinting || state.legacy)
        "Smart" -> !waitForCrit(state, landing)
        else -> false
    }

    fun stopSprint(mode: String, legacy: Boolean, onGround: Boolean, target: Boolean, clickNextTick: Boolean) =
        mode != "Ignore" && !legacy && !onGround && target && clickNextTick

    fun waitForCrit(state: State, landing: (ticks: Int, initialMotionY: Double) -> Int?): Boolean {
        if (state.fallFlying || !state.allowedIgnoringGround || state.onGround && !state.jumping) return false
        val next = ((state.cooldownDelay * 0.9f - 0.5f - state.waitedCooldownTicks) /
            state.serverTickSpeed.coerceAtLeast(0.001)).coerceAtLeast(0.0).toFloat()
        if (!state.onGround && state.verticalMotion <= 0) {
            if (state.fallDistance > 0 && state.cooldownProgress > 0.9f) return false
            val collision = landing((next + 1f).toInt(), state.verticalMotion)
            return collision == null || collision >= next.toInt()
        }
        val motion = if (state.onGround) state.jumpHeight else state.verticalMotion
        val untilFall = (motion / 0.08).toFloat()
        val untilCrit = next.coerceAtLeast(untilFall)
        val collision = landing((untilCrit + 5f).toInt(), if (state.onGround) state.verticalMotion + motion else motion)
        return collision == null || collision >= untilFall.toInt()
    }
}
