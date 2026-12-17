/* TriggerBot / CrosshairAttacker from LiquidBounce 0.43.0, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin

import net.minecraft.client.Minecraft
import org.badlion.client.AdminFeatures
import org.polyfrost.polyplus.client.admin.clicking.AttackClicker
import org.polyfrost.polyplus.client.admin.clicking.CrosshairAttackPlan
import org.polyfrost.polyplus.client.admin.clicking.CriticalDecision
import org.polyfrost.polyplus.client.admin.combat.AdminAttackInputAccess
import org.polyfrost.polyplus.client.admin.combat.AdminCombatClock
import org.polyfrost.polyplus.client.admin.combat.AdminTargets
import org.polyfrost.polyplus.client.admin.combat.CombatPlatform
import org.polyfrost.polyplus.client.admin.inventory.AutoToolPlatform
import org.polyfrost.polyplus.client.admin.simulation.FallingForecast
import org.polyfrost.polyplus.client.utils.ClientPlatform

object AdminTriggerBot {
    @Volatile var enabled = false
        private set
    private val clicker = AttackClicker()
    private val attacker = CrosshairAttackPlan()
    private var contextPlayer: Any? = null
    private var contextWorld: Any? = null
    private var ticks = 0L
    private var planReady = false
    @JvmStatic fun setEnabled(value: Boolean) {
        enabled = value && AdminFeatures.enabled("triggerbot")
        clear()
    }
    fun reset() { enabled = false; clear() }
    private fun clear() { contextPlayer = null; contextWorld = null; planReady = false; attacker.reset() }
    fun active() = enabled && AdminFeatures.enabled("triggerbot")

    /** Before vanilla consumes the attack input queue, once per game tick. */
    @JvmStatic fun beforeInput() {
        if (!active()) { if (enabled) reset(); return }
        val player = Minecraft.getInstance().player ?: run { clear(); return }
        val world = AutoToolPlatform.world()
        if (player !== contextPlayer || world !== contextWorld) {
            clear(); contextPlayer = player; contextWorld = world
            AdminCombatClock.clock.reset()
        }
        val options = TriggerBotOptions.snapshot()
        val now = System.nanoTime() / 1_000_000
        if (!planReady) { clicker.reset(now, options.clicker); planReady = true }
        clicker.beginTick(now, options.clicker,
            //? if > 1.8.9
            true,
            //? if = 1.8.9
            //false,
            CombatPlatform::cooldownProgress)
        ticks++
        if (ClientPlatform.currentScreen() != null) { attacker.reset(); return }
        val target = AdminTargets.accepts(CombatPlatform.crosshair()) && CombatPlatform.weapon(options.weapons)
        var state = CombatPlatform.criticalState() ?: return
        if (CriticalDecision.stopSprint(options.criticals, state.legacy, state.onGround, target, clicker.willClickAt(1))) {
            player.isSprinting = false
            state = state.copy(sprinting = false)
        }
        val critical = !target || CriticalDecision.ready(options.criticals, state, FallingForecast::landing)
        if (attacker.canAttack(ticks, target, critical, AutoToolPlatform.usingItem(), options.onItemUse,
            options.delayPostStopUse, CombatPlatform::stopUsing)) clicker.click(CombatPlatform::missTime, CombatPlatform::queueAttack)
    }
    @JvmStatic fun playerPressed(key: Any) {
        org.polyfrost.polyplus.client.admin.combat.CombatRequirements.pressed(key)
        if (!active() || !planReady || ClientPlatform.currentScreen() != null) return
        if ((CombatPlatform.attackKey() as AdminAttackInputAccess).`badlion$boundKey`() == key) clicker.pressedByPlayer()
    }
    @JvmStatic fun attackKeyDown(key: Any, original: Boolean): Boolean {
        if (!active() || !planReady || ClientPlatform.currentScreen() != null || key !== CombatPlatform.attackKey()) return original
        return clicker.clickAmount?.let { it > 0 } ?: original
    }
}
