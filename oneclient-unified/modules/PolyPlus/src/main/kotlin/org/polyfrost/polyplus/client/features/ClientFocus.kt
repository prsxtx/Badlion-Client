package org.polyfrost.polyplus.client.features

import net.minecraft.client.Minecraft
import org.polyfrost.oneconfig.api.notifications.v1.Notification
import org.polyfrost.oneconfig.api.notifications.v1.NotificationType
import org.polyfrost.oneconfig.api.notifications.v1.NotificationsManager
import org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig as Options
import org.polyfrost.polyplus.client.utils.ClientPlatform
import java.util.concurrent.ConcurrentHashMap

object ClientFocus {
    @Volatile private var quiet = false
    private val retired = ConcurrentHashMap.newKeySet<Long>()
    private fun informational(value: Notification) = (value.type == NotificationType.INFO || value.type == NotificationType.SUCCESS) && value.actions.isEmpty() && value.onClick == null && value.progress == null
    @JvmStatic fun visible(values: List<Notification>): List<Notification> {
        if (!quiet) return values
        return values.filter { value ->
            if (informational(value)) { retired.add(value.id); false } else true
        }
    }
    fun tick() {
        quiet = Options.focusWhilePlaying && Minecraft.getInstance().player != null && ClientPlatform.currentScreen() == null
        if (quiet) NotificationsManager.active // Queue hidden toasts for retirement, keeping their history.
        for (id in retired.toList()) if (retired.remove(id)) NotificationsManager.dismiss(id)
    }
}
