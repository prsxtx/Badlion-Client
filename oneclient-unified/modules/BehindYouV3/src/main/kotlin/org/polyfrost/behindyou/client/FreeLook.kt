package org.polyfrost.behindyou.client

import net.minecraft.client.CameraType
import net.minecraft.client.Minecraft
import org.polyfrost.oneconfig.api.event.v1.eventHandler
import org.polyfrost.oneconfig.api.event.v1.events.TickEvent

/** Camera-only orbit. Player aim and server-facing rotation remain untouched. */
object FreeLook {
    fun available(): Boolean = !org.oneclient.unified.runtime.UnifiedPlatform.loader().isModLoaded("freelook")
    private var owner: Any? = null
    private var previous = CameraType.FIRST_PERSON
    @get:JvmStatic var yaw = 0f
        private set
    @get:JvmStatic var pitch = 0f
        private set

    fun initialize() { eventHandler<TickEvent.End> { isActive(); Unit } }

    private fun hasScreen(): Boolean {
        //? if >= 26.2 {
        return Minecraft.getInstance().gui.screen() != null
        //?} else {
        //return Minecraft.getInstance().screen != null
        //?}
    }

    fun start(): Boolean {
        if (owner != null) return isActive()
        val mc = Minecraft.getInstance()
        val player = mc.player ?: return false
        if (!available() || !BehindYouConfig.isEnabled || !BehindYouConfig.FreeLookSettings.enabled || hasScreen() || !player.isAlive) return false
        //? if > 1.8.9
        if (mc.cameraEntity !== player || player.isSleeping) return false
        //? if = 1.8.9
        //if (mc.getCamera() !== player || player.isSleeping) return false
        previous = mc.options.cameraType
        //? if > 1.8.9 {
        yaw = player.yRot; pitch = player.xRot
        //?} else {
        //yaw = player.yaw; pitch = player.pitch
        //?}
        BehindYouClient.stopManagingPerspective()
        owner = player
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK)
        return true
    }

    fun stop() {
        if (owner == null) return
        owner = null
        val options = Minecraft.getInstance().options
        // Preserve an explicit perspective switch made while the key was held.
        if (options.cameraType == CameraType.THIRD_PERSON_BACK) options.setCameraType(previous)
    }

    @JvmStatic fun isActive(): Boolean {
        val tracked = owner ?: return false
        val mc = Minecraft.getInstance()
        val player = mc.player ?: run { stop(); return false }
        if (!BehindYouConfig.isEnabled || !BehindYouConfig.FreeLookSettings.enabled || player !== tracked || hasScreen() ||
            !player.isAlive || player.isSleeping || mc.options.cameraType != CameraType.THIRD_PERSON_BACK) {
            stop(); return false
        }
        //? if > 1.8.9
        if (mc.cameraEntity !== player) { stop(); return false }
        //? if = 1.8.9
        //if (mc.getCamera() !== player) { stop(); return false }
        return true
    }

    @JvmStatic fun turn(horizontal: Double, vertical: Double): Boolean {
        if (!isActive()) return false
        if (horizontal.isFinite() && vertical.isFinite()) {
            yaw = ((yaw.toDouble() + horizontal * 0.15) % 360.0).toFloat()
            pitch = (pitch.toDouble() + vertical * 0.15).coerceIn(-90.0, 90.0).toFloat()
        }
        return true
    }
}
