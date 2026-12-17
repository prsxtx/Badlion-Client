/* ModuleAimbot native adapter, LiquidBounce 0.43.0, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin

import net.minecraft.client.Minecraft
import org.badlion.client.AdminFeatures
import org.polyfrost.polyplus.client.PolyPlusConfig
import org.polyfrost.polyplus.client.admin.aiming.*
import org.polyfrost.polyplus.client.admin.combat.CombatRequirements
import org.polyfrost.polyplus.client.admin.combat.NativeTargetSelector
import org.polyfrost.polyplus.client.admin.inventory.AutoToolPlatform
import org.polyfrost.polyplus.client.utils.ClientPlatform
//? if > 1.8.9 {
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.boss.enderdragon.EndCrystal
import net.minecraft.world.level.ClipContext
import net.minecraft.world.phys.HitResult
import net.minecraft.world.phys.Vec3
//?} else {
/*import net.minecraft.entity.Entity
import net.minecraft.entity.EnderCrystalEntity as EndCrystal
import net.minecraft.util.math.Vec3d as Vec3
import net.minecraft.world.HitResult
*///?}

object AimbotOptions {
    private val options = AdminJsonOptions(AimbotSettings::class.java, ::AimbotSettings, AimbotSettings::validate,
        { PolyPlusConfig.adminAimbotJson }, { PolyPlusConfig.adminAimbotJson = it })
    fun snapshot() = options.snapshot()
    fun draft() = options.draft()
    fun save(settings: AimbotSettings) = options.save(settings)
}

object AdminAimbot {
    @Volatile var enabled = false
        private set
    private val engine = AimbotEngine()
    private var player: Any? = null
    private var world: Any? = null
    fun setEnabled(value: Boolean) { engine.reset(); AdminTargetRenderer.reset(); enabled = value && AdminFeatures.enabled("aimbot"); player = null; world = null }
    fun reset() { enabled = false; engine.reset(); AdminTargetRenderer.reset(); player = null; world = null }
    fun active() = enabled && AdminFeatures.enabled("aimbot")
    fun selected(): Entity? = if (active()) engine.selected?.identity as? Entity else null
    fun tick() {
        if (!active()) { if (enabled) reset(); return }
        val local = Minecraft.getInstance().player ?: run { engine.reset(); return }
        val currentWorld = AutoToolPlatform.world()
        if (player !== local || world !== currentWorld) { engine.reset(); player = local; world = currentWorld }
        val settings = AimbotOptions.snapshot()
        AdminTargetTextures.tick(settings.targetRendering)
        val candidates = mutableListOf<Entity>()
        // Crystals have their own FOV and range checks and precede the ordered living targets.
        //? if > 1.8.9
        val using = Minecraft.getInstance().options.keyUse.isDown
        //? if = 1.8.9
        //val using = Minecraft.getInstance().options.useKey.isPressed
        val ready = ClientPlatform.currentScreen() == null && CombatRequirements.met(settings.requires)
        if (ready && settings.crystals && (!settings.crystalsOnlyWhileUsing || using)) {
            candidates += NativeTargetSelector.entities().filter { it is EndCrystal &&
                NativeTargetSelector.distanceSquared(it) <= settings.range.toDouble() * settings.range && NativeTargetSelector.inFov(it, settings.target.fov) }
                .sortedByDescending(NativeTargetSelector::crosshairCos)
        }
        if (ready && (!settings.crystals || !settings.crystalsOnly))
            candidates += NativeTargetSelector.targets(0f, settings.range, settings.target)
        engine.tick(settings, NativeTargetSelector.rotation(), NativeTargetSelector.eye(),
            candidates.map { AimbotEngine.Target(it, NativeTargetSelector.hitbox(it), it is EndCrystal) }, ready, ::visible)
    }
    private fun visible(from: AimVector, to: AimVector): Boolean {
        val mc = Minecraft.getInstance(); val local = mc.player ?: return false
        val start = Vec3(from.x, from.y, from.z); val end = Vec3(to.x, to.y, to.z)
        //? if > 1.8.9
        return mc.level?.clip(ClipContext(start, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, local))?.type == HitResult.Type.MISS
        //? if = 1.8.9
        //return mc.world?.rayTrace(start, end)?.type != HitResult.Type.BLOCK
    }
    @JvmStatic fun render(partial: Float) {
        if (!active() || Minecraft.getInstance().player !== player || AutoToolPlatform.world() !== world) return
        val local = Minecraft.getInstance().player ?: return
        val settings = AimbotOptions.snapshot()
        val rotation = engine.render(settings, partial, org.polyfrost.polyplus.client.admin.timing.AdminTimer.speed(), ClientPlatform.currentScreen() != null,
            !AutoToolPlatform.playerInventoryActive() || AutoToolPlatform.inventoryScreenOpen()) ?: return
        //? if > 1.8.9 {
        local.xRotO = local.xRot; local.yRotO = local.yRot
        local.yBob = local.yRot; local.yBobO = local.yRot
        local.yRot = AimRotation.wrap(rotation.yaw); local.xRot = rotation.pitch.coerceIn(-90f, 90f)
        //?} else {
        /*local.lastPitch = local.pitch; local.lastYaw = local.yaw
        local.easedYaw = local.yaw; local.lastEasedYaw = local.yaw
        local.yaw = AimRotation.wrap(rotation.yaw); local.pitch = rotation.pitch.coerceIn(-90f, 90f)
        *///?}
    }
    @JvmStatic fun mouseTurn(entity: Any, yaw: Double, pitch: Double) {
        if (entity !== Minecraft.getInstance().player || yaw == 0.0 && pitch == 0.0) return
        CombatRequirements.mouseMoved()
        if (active()) engine.mouseTurn(yaw, pitch)
    }
}
