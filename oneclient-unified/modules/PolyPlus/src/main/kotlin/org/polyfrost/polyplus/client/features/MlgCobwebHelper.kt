package org.polyfrost.polyplus.client.features

import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.Minecraft
import org.badlion.client.LandingPrediction
import org.badlion.titans.geometry.Vec3
import org.badlion.titans.geometry.WorldBuffer
import org.polyfrost.compose.render.PolyColor
import org.polyfrost.oneconfig.api.config.v1.Config
import org.polyfrost.oneconfig.api.config.v1.annotations.Color
import org.polyfrost.oneconfig.api.config.v1.annotations.Keybind
import org.polyfrost.oneconfig.api.config.v1.annotations.Slider
import org.polyfrost.oneconfig.api.config.v1.annotations.Switch
import org.polyfrost.oneconfig.api.event.v1.eventHandler
import org.polyfrost.oneconfig.api.event.v1.events.TickEvent
import org.polyfrost.oneconfig.api.ui.v1.keybind.KeyModifiers
import org.polyfrost.oneconfig.api.ui.v1.keybind.OneConfigKeybind
import org.polyfrost.polyplus.client.utils.ClientPlatform
import kotlin.math.floor

//? if >1.8.9 {
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.world.level.ClipContext
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.HitResult
import net.minecraft.world.phys.Vec3 as GameVec
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor as MlgGraphics
//?} else {
/*import net.minecraft.client.gui.GuiGraphics as MlgGraphics
*///?}
//?} else {
/*import net.minecraft.util.math.BlockPos
import net.minecraft.client.render.Window
import net.minecraft.util.math.Direction
import net.minecraft.util.math.Vec3d as GameVec
import net.minecraft.block.Blocks
import net.minecraft.item.Item
import net.minecraft.world.HitResult
*///?}

object MlgCobwebConfig : Config("badlion-mlg-cobweb.json", "MLG Cobweb", Category.COMBAT) {
    @Switch(title = "Enabled", description = "Check whether walking or jumping toward the selected block allows a cobweb landing.")
    @JvmStatic var enabled = false
    @Keybind(title = "Lock Landing Block", description = "Aim at a block below you and press this key. Press again to clear it.")
    var lockTarget = OneConfigKeybind(intArrayOf(InputConstants.KEY_J), null, KeyModifiers.NONE, 0L) { pressed ->
        if (pressed && enabled && ClientPlatform.currentScreen() == null) MlgCobwebHelper.toggleTarget()
        true
    }
    @Switch(title = "Only While Holding Cobweb")
    @JvmStatic var onlyHeld = true
    @Switch(title = "Show Fall Trajectory")
    @JvmStatic var trajectory = true
    @Slider(title = "Prediction Ticks", min = 5f, max = 40f, step = 1f)
    @JvmStatic var predictionTicks = 20
    @Color(title = "Ready Color")
    @JvmStatic var readyColor = PolyColor.rgba(60, 255, 120, 255)
    @Color(title = "Aim at Landing Block Color")
    @JvmStatic var aimColor = PolyColor.rgba(255, 175, 50, 255)
}

object MlgCobwebHelper {
    private data class Preview(val path: List<Vec3>, val x: Int, val y: Int, val z: Int, val ready: Boolean)
    private data class Plan(val target: Vec3, val result: LandingPrediction.CobwebResult, val label: String)
    @Volatile private var preview: Preview? = null
    @Volatile private var plan: Plan? = null
    private var world: Any? = null
    private var targetLock: Vec3? = null
    private var ticksUntilPlan = 0

    fun toggleTarget() {
        targetLock = if (targetLock == null) plan?.target else null
        ticksUntilPlan = 0
    }

    fun initialize() {
        MlgCobwebConfig.preload()
        eventHandler<TickEvent.End> { update(); Unit }
    }

    private fun update() {
        preview = null
        if (!MlgCobwebConfig.enabled) {
            targetLock = null
            plan = null
            return
        }
        if (ClientPlatform.currentScreen() != null) return
        val mc = Minecraft.getInstance()
        //? if > 1.8.9
        val level = mc.level
        //? if = 1.8.9
        //val level = mc.world
        if (world !== level) {
            world = level
            targetLock = null
            plan = null
        }
        if (level == null) return
        val player = mc.player ?: return
        if (player.isSpectator || !player.isAlive || player.isInWater()) return
        //? if >1.8.9 {
        val velocity = player.deltaMovement
        val grounded = player.onGround()
        val yaw = player.yRot
        val pitch = player.xRot
        val speed = player.speed.toDouble()
        val eye = player.eyePosition
        val reach = player.blockInteractionRange()
        if (player.abilities.flying || player.isFallFlying) return
        val holding = player.mainHandItem.`is`(Blocks.COBWEB.asItem()) || player.offhandItem.`is`(Blocks.COBWEB.asItem())
        //?} else {
        /*val velocity = GameVec(player.velocityX, player.velocityY, player.velocityZ)
        val grounded = player.onGround
        val yaw = player.yaw
        val pitch = player.pitch
        val speed = player.speed.toDouble()
        val eye = player.getEyePosition(1f)
        val reach = mc.interactionManager?.reach?.toDouble() ?: return
        if (player.abilities.flying) return
        val holding = player.itemInHand?.item == Item.byBlock(Blocks.WEB)
        *///?}
        if (MlgCobwebConfig.onlyHeld && !holding) {
            plan = null
            return
        }
        val trace = LandingPrediction.Trace { from, to ->
            //? if >1.8.9 {
            val hit = level.clip(ClipContext(GameVec(from.x, from.y, from.z), GameVec(to.x, to.y, to.z),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player))
            if (hit.type != HitResult.Type.BLOCK) null
            else LandingPrediction.Collision(Vec3(hit.location.x, hit.location.y, hit.location.z), hit.direction == Direction.UP)
            //?} else {
            /*val hit = level.rayTrace(GameVec(from.x, from.y, from.z), GameVec(to.x, to.y, to.z), false, true, false)
            if (hit == null || hit.type != HitResult.Type.BLOCK) null
            else LandingPrediction.Collision(Vec3(hit.facePos.x, hit.facePos.y, hit.facePos.z), hit.face == Direction.UP)
            *///?}
        }
        val feet = Vec3(player.x, player.y, player.z)
        val eyePoint = Vec3(eye.x, eye.y, eye.z)
        if (grounded) {
            if (ticksUntilPlan-- > 0) return
            ticksUntilPlan = 3
            val radians = Math.toRadians(yaw.toDouble())
            val tilt = Math.toRadians(pitch.toDouble())
            val look = Vec3(-kotlin.math.sin(radians) * kotlin.math.cos(tilt), -kotlin.math.sin(tilt), kotlin.math.cos(radians) * kotlin.math.cos(tilt))
            val hit = trace.cast(eyePoint, eyePoint.add(look.scale(96.0)))
            val selected = targetLock ?: hit?.takeIf { it.top() }?.point()?.let {
                Vec3(floor(it.x) + .5, it.y, floor(it.z) + .5)
            }
            if (selected == null || selected.y >= feet.y - .25 || selected.subtract(feet).length() > 96) {
                plan = null
                if (selected != null && selected.y >= feet.y - .25) targetLock = null
                return
            }
            val pos = BlockPos(floor(selected.x).toInt(), kotlin.math.ceil(selected.y - .001).toInt(), floor(selected.z).toInt())
            //? if >1.8.9 {
            val replaceable = level.getBlockState(pos).canBeReplaced()
            //?} else {
            /*val replaceable = level.getBlockState(pos).block.material.isReplaceable
            *///?}
            val outcome = if (replaceable) LandingPrediction.cobweb(feet, selected, (speed * 2.15).coerceIn(.03, 1.0),
                player.isSprinting, .42, eyePoint.y - feet.y, reach, trace) else LandingPrediction.CobwebResult(false, false)
            val approach = when (outcome.approach()) {
                LandingPrediction.Approach.WALK -> "Walk only"
                LandingPrediction.Approach.JUMP -> "Jump only"
                LandingPrediction.Approach.BOTH -> "Walk or jump"
                else -> "Neither"
            }
            val blocks = String.format(java.util.Locale.ROOT, "%.1f", feet.y - selected.y)
            plan = Plan(selected, outcome, "$approach  |  $blocks blocks")
            return
        }
        plan = null
        ticksUntilPlan = 0
        if (velocity.y >= -.08) return
        val result = LandingPrediction.predict(feet, Vec3(velocity.x, velocity.y, velocity.z), MlgCobwebConfig.predictionTicks, trace)
        val landing = result.landing() ?: return
        val x = floor(landing.x).toInt()
        val y = kotlin.math.ceil(landing.y - .001).toInt()
        val z = floor(landing.z).toInt()
        val pos = BlockPos(x, y, z)
        //? if >1.8.9 {
        if (!level.getBlockState(pos).canBeReplaced()) return
        val aimed = mc.hitResult as? BlockHitResult
        val ready = holding && aimed?.type == HitResult.Type.BLOCK && aimed.direction == Direction.UP &&
            aimed.blockPos.above() == pos && player.eyePosition.distanceTo(aimed.location) <= player.blockInteractionRange()
        //?} else {
        /*if (!level.getBlockState(pos).block.material.isReplaceable) return
        val aimed = mc.crosshairTarget
        val ready = holding && aimed?.type == HitResult.Type.BLOCK && aimed.face == Direction.UP &&
            aimed.pos.up() == pos && eye.distanceTo(aimed.facePos) <= mc.interactionManager.reach.toDouble()
        *///?}
        preview = Preview(result.path(), x, y, z, ready)
    }

    fun render(buffer: WorldBuffer) {
        if (!MlgCobwebConfig.enabled || ClientPlatform.currentScreen() != null) return
        val p = preview
        if (p == null) {
            val selected = plan ?: return
            val viable = selected.result.walk() || selected.result.jump()
            val color = if (viable) MlgCobwebConfig.readyColor.argb else MlgCobwebConfig.aimColor.argb
            renderSquare(buffer, floor(selected.target.x), selected.target.y + .015, floor(selected.target.z), color)
            return
        }
        val color = if (p.ready) MlgCobwebConfig.readyColor.argb else MlgCobwebConfig.aimColor.argb
        renderSquare(buffer, p.x.toDouble(), p.y + .015, p.z.toDouble(), color)
        if (MlgCobwebConfig.trajectory) for (i in 1 until p.path.size) {
            buffer.cosmeticLine(p.path[i-1], p.path[i], color, 1f)
        }
    }

    private fun renderSquare(buffer: WorldBuffer, x: Double, y: Double, z: Double, color: Int) {
        val corners = listOf(Vec3(x,y,z), Vec3(x+1,y,z), Vec3(x+1,y,z+1), Vec3(x,y,z+1))
        for (i in corners.indices) buffer.cosmeticLine(corners[i], corners[(i+1)%4], color, 2f)
        buffer.cosmeticLine(corners[0], corners[2], color, 1f)
        buffer.cosmeticLine(corners[1], corners[3], color, 1f)
    }

    private fun hudLabel(): Plan? = plan.takeIf { MlgCobwebConfig.enabled && ClientPlatform.currentScreen() == null }

    //? if >1.8.9 {
    @JvmStatic fun renderHud(graphics: MlgGraphics) {
        val mc = Minecraft.getInstance()
        //? if >=26.2 {
        if (mc.gui.hud.isHidden) return
        //?} else {
        /*if (mc.options.hideGui) return
        *///?}
        val value = hudLabel() ?: return
        val color = if (value.result.walk() || value.result.jump()) MlgCobwebConfig.readyColor.argb else MlgCobwebConfig.aimColor.argb
        val x = (mc.window.guiScaledWidth - mc.font.width(value.label)) / 2
        val y = mc.window.guiScaledHeight / 2 + 20
        //? if >=26.1 {
        graphics.text(mc.font, value.label, x, y, color)
        //?} else {
        /*graphics.drawString(mc.font, value.label, x, y, color)
        *///?}
    }
    //?} else {
    /*@JvmStatic fun renderHud() {
        val mc = Minecraft.getInstance()
        if (mc.options.hideGui) return
        val value = hudLabel() ?: return
        val window = Window(mc)
        val color = if (value.result.walk() || value.result.jump()) MlgCobwebConfig.readyColor.argb else MlgCobwebConfig.aimColor.argb
        mc.textRenderer.drawWithShadow(value.label, (window.width - mc.textRenderer.getWidth(value.label)) / 2f, window.height / 2f + 20, color)
    }
    *///?}
}
