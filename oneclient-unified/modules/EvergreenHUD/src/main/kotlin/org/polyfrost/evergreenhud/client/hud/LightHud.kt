package org.polyfrost.evergreenhud.client.hud

//? if > 1.8.9
import net.minecraft.world.level.LightLayer
//? if = 1.8.9
//import net.minecraft.world.LightType as LightLayer
import org.polyfrost.evergreenhud.client.utils.CachedTextHud
import org.polyfrost.oneconfig.api.config.v1.annotations.Switch
import org.polyfrost.oneconfig.utils.v1.dsl.mc
import kotlin.time.Duration.Companion.milliseconds

/** Reads world light, independent of the client's brightness/gamma setting. */
class LightHud : CachedTextHud("Light", Category.INFO, prefix = "", defaultText = "Block: 0 | Sky: 15") {
    @Switch(title = "Show Block Light") var showBlock = true
    @Switch(title = "Show Sky Light") var showSky = true

    override fun getText(): String {
        val player = mc.player
        val world = mc.level
        val preview = !isReal || player == null || world == null
        val block = if (preview) 0 else world.getBrightness(LightLayer.BLOCK, player.blockPosition())
        val sky = if (preview) 15 else world.getBrightness(LightLayer.SKY, player.blockPosition())
        return buildList {
            if (showBlock) add("Block: $block")
            if (showSky) add("Sky: $sky")
        }.joinToString(" | ")
    }

    override fun updateFrequency(): Long = 250.milliseconds.inWholeNanoseconds
}
