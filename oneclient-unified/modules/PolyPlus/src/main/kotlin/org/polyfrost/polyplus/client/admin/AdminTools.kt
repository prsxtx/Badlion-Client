@file:OptIn(org.polyfrost.oneconfig.api.ui.v1.ExperimentalOneConfigUiApi::class)

package org.polyfrost.polyplus.client.admin

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.badlion.client.AdminFeatures
import org.polyfrost.oneconfig.api.event.v1.eventHandler
import org.polyfrost.oneconfig.api.event.v1.events.TickEvent
import org.polyfrost.oneconfig.api.ui.v1.page.OneConfigPages
import org.polyfrost.polyplus.client.gui.AdminToolsPage
import org.polyfrost.polyplus.client.utils.ClientPlatform

/** Sidebar access is refreshed on the client thread; gameplay checks authority again at every hook. */
object AdminTools {
    private var initialized = false
    private var identity: java.util.UUID? = null
    var authorized by mutableStateOf(false)
        private set

    fun initialize() {
        if (initialized) return
        initialized = true
        AdminTickBase.initialize()
        AdminScaffold.initialize()
        org.polyfrost.polyplus.client.admin.aiming.AdminTargetRenderer.initialize()
        org.polyfrost.polyplus.client.admin.input.AdminBindings.initialize()
        eventHandler<TickEvent.Start> { org.polyfrost.polyplus.client.admin.inventory.AdminHotbar.tick(); AdminBacktrack.startTick(); AdminTpAura.tickStart(); AdminScaffold.tickStart(); Unit }
        eventHandler<TickEvent.End> { refresh(); AdminAutoTool.tick(); AdminAimbot.tick(); AdminBacktrack.endTick(); AdminTpAura.tickEnd(); AdminScaffold.tickEnd(); org.polyfrost.polyplus.client.admin.visual.NativeVisualRenderer.maintain(); Unit }
    }

    internal fun refresh() {
        val allowed = AdminFeatures.enabled()
        val owner = if (allowed) ClientPlatform.localPlayerUuid() else null
        if (identity != owner) {
            // Keep stored movement preferences on first authorization, but disarm
            // them on sign-out, role loss or an account switch.
            if (identity != null) AdminMovementModules.reset()
            AdminFastBreak.reset()
            AdminAutoTool.reset()
            AdminTriggerBot.reset()
            AdminAimbot.reset()
            AdminBacktrack.reset()
            AdminTickBase.reset()
            AdminTpAura.reset()
            AdminScaffold.reset()
            AdminChams.reset()
            AdminESP.reset()
            org.polyfrost.polyplus.client.admin.combat.CombatRequirements.reset()
            org.polyfrost.polyplus.client.admin.input.AdminBindings.clear()
            org.polyfrost.polyplus.client.admin.inventory.AdminHotbar.clear()
            identity = owner
        }
        authorized = allowed
        val registered = OneConfigPages.byId(AdminToolsPage.id)
        if (allowed && registered == null) OneConfigPages.register(AdminToolsPage)
        if (!allowed && registered === AdminToolsPage) OneConfigPages.unregister(AdminToolsPage.id)
    }
}
