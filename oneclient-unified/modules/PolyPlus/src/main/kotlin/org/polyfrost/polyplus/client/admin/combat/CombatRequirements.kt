/* KillAuraRequirements / InputTracker predicates, LiquidBounce 0.43.0, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin.combat

import net.minecraft.client.Minecraft
import org.badlion.client.AdminFeatures
import org.polyfrost.polyplus.client.admin.inventory.AutoToolPlatform
import org.polyfrost.polyplus.client.utils.ClientPlatform
//? if > 1.8.9
import net.minecraft.core.component.DataComponents

object CombatRequirements {
    private var lastPress = Long.MIN_VALUE
    private var lastMouse = Long.MIN_VALUE
    private var context: Any? = null
    fun reset() { lastPress = Long.MIN_VALUE; lastMouse = Long.MIN_VALUE; context = null }
    private fun syncContext() {
        val player = Minecraft.getInstance().player
        if (context !== player) { lastPress = Long.MIN_VALUE; lastMouse = Long.MIN_VALUE; context = player }
    }
    fun mouseMoved() { if (AdminFeatures.enabled()) { syncContext(); lastMouse = System.nanoTime() / 1_000_000 } }
    fun pressed(key: Any) {
        if (!AdminFeatures.enabled() || ClientPlatform.currentScreen() != null) return
        syncContext()
        if ((CombatPlatform.attackKey() as AdminAttackInputAccess).`badlion$boundKey`() == key) lastPress = System.nanoTime() / 1_000_000
    }
    fun met(requirements: Set<String>): Boolean {
        val player = Minecraft.getInstance().player ?: return false
        syncContext()
        val now = System.nanoTime() / 1_000_000
        return requirements.all { requirement -> when (requirement) {
            "Click" -> {
                //? if > 1.8.9
                val down = Minecraft.getInstance().options.keyAttack.isDown
                //? if = 1.8.9
                //val down = Minecraft.getInstance().options.attackKey.isPressed
                down || lastPress != Long.MIN_VALUE && now - lastPress <= 250
            }
            "MouseMovement" -> lastMouse != Long.MIN_VALUE && now - lastMouse <= 100
            "Weapon" -> CombatPlatform.weapon(setOf("Sword", "Knockback",
                //? if > 1.8.9
                "Axe", "Mace",
            ))
            "EmptyHand" -> {
                //? if > 1.8.9
                player.mainHandItem.isEmpty
                //? if = 1.8.9
                //player.itemInHand == null
            }
            "VanillaName" -> {
                //? if > 1.8.9
                player.mainHandItem.get(DataComponents.CUSTOM_NAME) == null
                //? if = 1.8.9
                //player.itemInHand?.hasCustomHoverName() != true
            }
            "NotBreaking" -> !AutoToolPlatform.breaking()
            else -> false
        } }
    }
}
