package org.polyfrost.polyplus.client.titans

import net.minecraft.client.Minecraft
import org.badlion.titans.geometry.ClothSimulation
import org.badlion.titans.geometry.MeshBuffer
import org.badlion.titans.cosmetics.AsyncRenderCache
import org.badlion.titans.cosmetics.Selection
import org.badlion.titans.geometry.CapeFrames
import org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig as Options
import org.polyfrost.polyplus.client.bedrock.geometry.PlayerModelBone
import org.polyfrost.polyplus.client.bedrock.playback.BoneTransform
import org.polyfrost.polyplus.client.bedrock.render.BedrockAttachedModelRenderer.DrawCall
import org.polyfrost.polyplus.client.gui.preview.PlayerPreviewRenderer
import org.polyfrost.polyplus.client.gui.preview.PreviewTimeline
import org.polyfrost.polyplus.client.network.http.responses.BodySlot
import org.polyfrost.polyplus.client.render.PlayerRenderContext
import org.polyfrost.polyplus.client.utils.ClientPlatform
import org.joml.Vector3f
import java.util.UUID
import kotlin.math.*

/** Original fixed-step solver, one bounded simulation per player; no movement or server state is changed. */
object TitansCloth {
    private class State(val solver: ClothSimulation = ClothSimulation(), var time: Double = -1.0,
        var x: Double = 0.0, var y: Double = 0.0, var z: Double = 0.0, var yaw: Float = 0f) {
        // Read/written only by the single geometry worker; coordinates above belong to the render thread.
        var solverTime = -1.0
    }
    private data class Frame(val step: Long, val crouching: Boolean, val simulated: Boolean, val compact: Boolean)
    private val geometry = AsyncRenderCache<State, List<TitansProcedural.Part>>(64, 8, "badlion-cape-physics")
    private val world = object : LinkedHashMap<UUID, State>(32, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<UUID, State>?) = size > 64
    }
    private var studio = State()
    fun clear() { geometry.clear(); world.clear(); nativeCapeAllowed.clear(); studio = State() }
    private val nativeCapeAllowed = object : LinkedHashMap<UUID, Boolean>(32, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<UUID, Boolean>?) = size > 128
    }
    fun observeCape(owner: UUID, allowed: Boolean) { nativeCapeAllowed[owner] = allowed }

    @JvmStatic fun enabled(owner: UUID): Boolean = enabledForLook(owner, TitansService.profile(owner))

    private fun enabledForLook(owner: UUID, look: Selection?): Boolean {
        val cape = look?.id("cape") ?: return false
        if (!CapeFrames.supported(cape)) return false
        val simulate = Options.titansClothCapes && org.polyfrost.polyplus.client.features.ClientPolicies.allowed("clothCapes") &&
            (PlayerPreviewRenderer.isRenderingPreview() || ClientPlatform.isLocalPlayerUuid(owner))
        if (!simulate && look.size("cape") == 100) return false
        if (PlayerPreviewRenderer.isRenderingPreview()) return true
        if (nativeCapeAllowed[owner] != true) return false
        //? if > 1.8.9 {
        val player = Minecraft.getInstance().level?.getPlayerByUUID(owner) ?: return false
        if (player.isFallFlying || player.isVisuallySwimming || player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).item == net.minecraft.world.item.Items.ELYTRA) return false
        //?}
        return true
    }

    fun draws(owner: UUID, context: PlayerRenderContext, chest: Boolean, hidden: Set<BodySlot>): List<DrawCall> {
        val look = TitansService.profile(owner) ?: return emptyList()
        return drawsForLook(owner, look, context, chest, hidden)
    }

    internal fun drawsForLook(owner: UUID, look: Selection, context: PlayerRenderContext, chest: Boolean, hidden: Set<BodySlot>): List<DrawCall> {
        if (BodySlot.Cape in hidden || !enabledForLook(owner, look)) return emptyList()
        val texture = TitansCapes.capeTexture(owner, look) ?: return emptyList()
        val preview = PlayerPreviewRenderer.isRenderingPreview()
        var state = if (preview) studio else world.getOrPut(owner) { State() }
        val seconds = if (preview) PreviewTimeline.seconds() else System.nanoTime() / 1e9
        //? if > 1.8.9
        val player = Minecraft.getInstance().level?.getPlayerByUUID(owner)
        //? if = 1.8.9
        //val player = Minecraft.getInstance().world?.players?.firstOrNull { it.uuid == owner }
        val x = if (preview) 0.0 else player?.x ?: 0.0
        val y = if (preview) 0.0 else player?.y ?: 0.0
        val z = if (preview) 0.0 else player?.z ?: 0.0
        //? if > 1.8.9
        val yaw = if (preview) 0f else player?.yBodyRot ?: 0f
        //? if = 1.8.9
        //val yaw = if (preview) 0f else player?.bodyYaw ?: 0f
        if (seconds < state.time || (x-state.x).pow(2)+(y-state.y).pow(2)+(z-state.z).pow(2)>16) {
            state = State(); if (preview) studio = state else world[owner] = state
        }
        val delta = if (state.time < 0) 0.0 else (seconds-state.time).coerceIn(0.0, .1)
        val angle = Math.toRadians(yaw.toDouble())
        val dx = if (delta > .0001) (x-state.x)/delta else 0.0
        val dy = if (delta > .0001) (y-state.y)/delta else 0.0
        val dz = if (delta > .0001) (z-state.z)/delta else 0.0
        val turn = if (delta > .0001) ((yaw-state.yaw+540f)%360f-180f)/delta else 0.0
        val motion = ClothSimulation.Motion((-dx*sin(angle)+dz*cos(angle)).toFloat(),
            (dx*cos(angle)+dz*sin(angle)).toFloat(),dy.toFloat(),turn.toFloat(),context.isCrouching)
        state.time = seconds; state.x=x; state.y=y; state.z=z; state.yaw=yaw
        val simulate = Options.titansClothCapes && org.polyfrost.polyplus.client.features.ClientPolicies.allowed("clothCapes") && (preview || ClientPlatform.isLocalPlayerUuid(owner))
        val parts = prepare(state, seconds, motion, simulate,
            TitansQuality.animationFps(owner), TitansQuality.compactCape(owner)) ?: return emptyList()
        val size = look.size("cape") / 100f
        val clearance = if (chest) 2f else .25f
        val sample = mapOf("procedural" to BoneTransform(position = Vector3f(0f, if (chest) .85f else 0f, clearance), scale = Vector3f(size)))
        return parts.map { DrawCall(it.model, texture, sample, 1f) }
    }

    private fun prepare(state: State, seconds: Double, motion: ClothSimulation.Motion, simulated: Boolean, fps: Int, compact: Boolean): List<TitansProcedural.Part>? {
        val frame = Frame(if (simulated) (seconds * fps).toLong() else 0L, motion.crouching(), simulated, compact)
        return geometry.request(state, frame) {
            val delta = if (state.solverTime < 0) 0.0 else (seconds - state.solverTime).coerceIn(0.0, .1)
            if (simulated) state.solver.advance(motion, delta.toFloat())
            state.solverTime = seconds
            val solver = if (simulated) state.solver else ClothSimulation()
            TitansProcedural.parts(solver.geometry(MeshBuffer.WHITE, motion.crouching(), compact), PlayerModelBone.BODY)
        }
    }
}
