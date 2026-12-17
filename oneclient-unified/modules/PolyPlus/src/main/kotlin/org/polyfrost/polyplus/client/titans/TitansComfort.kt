package org.polyfrost.polyplus.client.titans

import net.minecraft.client.Minecraft
import org.polyfrost.oneconfig.api.event.v1.eventHandler
import org.polyfrost.oneconfig.api.event.v1.events.TickEvent
import org.polyfrost.oneconfig.api.notifications.v1.Notifications
import org.polyfrost.polyplus.client.PolyPlusConfig as Options
import org.polyfrost.polyplus.client.utils.ClientPlatform
//? if > 1.8.9
import net.minecraft.client.gui.screens.DeathScreen
//? if = 1.8.9
//import net.minecraft.client.gui.screen.game.DeathScreen

/** Independent local comfort controls, off until enabled in the existing menu. */
object TitansComfort {
    private var deathPlayer: Any? = null
    private var deathScreen: Any? = null
    private var requested = false
    private var diedAt = 0L
    private var nextToolNotice = 0L
    fun initialize() { eventHandler<TickEvent.End> { tick(); Unit } }

    private fun tick() {
        val mc = Minecraft.getInstance()
        val player = mc.player
        val screen = ClientPlatform.currentScreen()
        if (!Options.titansAutoRespawn || player == null || player.isAlive || screen !is DeathScreen) {
            deathPlayer = null; deathScreen = null; requested = false; diedAt = 0; return
        }
        // Hardcore deaths keep their normal spectator/title choices.
        //? if > 1.8.9
        if (mc.level?.levelData?.isHardcore != false) return
        //? if = 1.8.9
        //if (mc.world?.data?.isHardcore != false) return
        if (deathPlayer !== player || deathScreen !== screen) {
            deathPlayer = player; deathScreen = screen; requested = false; diedAt = System.nanoTime()
        }
        if (!requested && System.nanoTime() - diedAt >= Options.titansRespawnDelay.coerceIn(0, 5000) * 1_000_000L) {
            requested = true
            player.respawn()
            if (ClientPlatform.currentScreen() === screen) ClientPlatform.setScreen(null)
        }
    }

    @JvmStatic fun protectTool(): Boolean {
        if (!Options.titansToolGuard) return false
        val player = Minecraft.getInstance().player ?: return false
        //? if > 1.8.9
        val stack = player.mainHandItem
        //? if = 1.8.9
        //val stack = player.itemInHand ?: return false
        //? if > 1.8.9
        val protect = stack.isDamageableItem && stack.maxDamage - stack.damageValue <= Options.titansToolGuardRemaining.coerceIn(1, 100)
        //? if = 1.8.9
        //val protect = stack.isDamageable && stack.maxDamage - stack.damage <= Options.titansToolGuardRemaining.coerceIn(1, 100)
        if (protect && System.nanoTime() >= nextToolNotice) {
            nextToolNotice = System.nanoTime() + 5_000_000_000L
            Notifications.info("Tool protected", "The held item is nearly broken. Repair it or disable ToolGuard to use it.")
        }
        return protect
    }
}
