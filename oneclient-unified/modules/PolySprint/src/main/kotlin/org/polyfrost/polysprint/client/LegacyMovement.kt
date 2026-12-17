//? if = 1.8.9 {
/*package org.polyfrost.polysprint.client

import java.lang.ref.WeakReference
import net.minecraft.client.Minecraft
import net.minecraft.block.Blocks
import net.minecraft.item.BlockItem
import net.minecraft.item.Item
import net.minecraft.item.SnowLayerItem
import net.minecraft.util.math.BlockPos
import org.badlion.client.AdminFeatures
import org.polyfrost.oneconfig.api.config.v1.Config
import org.polyfrost.oneconfig.api.config.v1.annotations.Switch

object EagleConfig : Config("badlion-eagle.json", "Eagle", Category.COMBAT) {
    @JvmStatic @Switch(title = "Enabled", description = "Automatically sneak over air while holding a building block. Requires a verified Admin account.")
    var enabled = false
    @JvmStatic @Switch(title = "Block Check", description = "Activate Eagle only while holding a building block.")
    var blockCheck = true
    @JvmStatic @Switch(title = "Sneak Press", description = "Hold the sneak key to let Eagle control sneaking at the edge. Releasing it restores normal input.")
    var sneakPress = false
    @JvmStatic @Switch(title = "Look Down", description = "Apply automatic sneak only when looking down at least 45 degrees.")
    var lookDown = false
}

object KeepSprintConfig : Config("badlion-keep-sprint.json", "KeepSprint", Category.COMBAT) {
    @JvmStatic @Switch(title = "Enabled", description = "Keep sprinting after attacks. Requires a verified Admin or Owner account. Takes precedence over Vanilla Combat Movement.")
    var enabled = false
    @JvmStatic @Switch(title = "Fake FOV", description = "Briefly reproduce the normal hit-related FOV change while keeping sprint.")
    var fakeFov = true
    @JvmStatic @Switch(title = "Preserve Hit Reduction", description = "Keep normal attack movement damping while hurt, so received knockback can still be reduced without stopping sprint.")
    var preserveHitReduction = true
}

/** Independent implementation of the observed v10 behavior; no addon classes are loaded. */
object LegacyMovement {
    private var fovOwner = WeakReference<Any>(null)
    private var fovDeadline = 0L

    fun initialize() {
        EagleConfig.preload()
        KeepSprintConfig.preload()
    }

    @JvmStatic fun sneak(input: Any, original: Boolean): Boolean {
        // Manual and toggle sneak remain authoritative when the automatic request ends.
        if (!EagleConfig.enabled || !AdminFeatures.enabled("eagle")) return original
        val mc = Minecraft.getInstance()
        val player = mc.player ?: return original
        val world = mc.world ?: return original
        if (input !== player.input || isScreenOpen()) return original
        if (EagleConfig.lookDown && player.pitch < 45f) return original
        if (EagleConfig.blockCheck) {
            val item = player.itemInHand?.item ?: return original
            if (item !is BlockItem || item is SnowLayerItem || item == Item.byBlock(Blocks.WEB)) return original
        }
        if (EagleConfig.sneakPress && !PolySprintClient.isKeyPhysicallyDown(mc.options.keyShift)) return original
        val edge = world.isAir(BlockPos(player.x, player.y - 1.0, player.z))
        return if (EagleConfig.sneakPress) edge else original || edge
    }

    @JvmStatic fun keepSprint(player: Any): Boolean =
        player === Minecraft.getInstance().player &&
            KeepSprintConfig.enabled && AdminFeatures.enabled("keepsprint")

    @JvmStatic fun damping(player: Any, original: Double): Double {
        if (!keepSprint(player)) return original
        // Sprint preservation must not remove the normal attack damping used
        // while recovering from a hit. Incoming knockback itself is unchanged.
        if (KeepSprintConfig.preserveHitReduction && Minecraft.getInstance().player?.damagedTimer?.let { it > 0 } == true) return original
        if (KeepSprintConfig.fakeFov && Minecraft.getInstance().player?.isSprinting == true) {
            fovOwner = WeakReference(player)
            fovDeadline = System.nanoTime() + 250_000_000L
        }
        return 1.0
    }

    @JvmStatic fun fov(player: Any, original: Float): Float {
        if (fovOwner.get() !== player) return original
        if (!keepSprint(player) || !KeepSprintConfig.fakeFov || System.nanoTime() > fovDeadline) {
            fovOwner.clear()
            return original
        }
        if (Minecraft.getInstance().player?.isSprinting != true) return original
        fovOwner.clear()
        return original * 0.9f
    }
}
*///?}
