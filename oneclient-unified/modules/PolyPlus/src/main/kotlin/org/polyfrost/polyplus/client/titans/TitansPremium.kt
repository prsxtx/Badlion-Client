package org.polyfrost.polyplus.client.titans

import net.minecraft.client.Minecraft
import org.badlion.titans.cosmetics.PremiumLook
import org.badlion.titans.cosmetics.Selection
import org.badlion.titans.cosmetics.AsyncRenderCache
import org.badlion.titans.geometry.PremiumAttachments
import org.polyfrost.polyplus.client.bedrock.geometry.PlayerModelBone
import org.polyfrost.polyplus.client.bedrock.render.BedrockAttachedModelRenderer.DrawCall
import org.polyfrost.polyplus.client.gui.preview.PlayerPreviewRenderer
import org.polyfrost.polyplus.client.gui.preview.PreviewTimeline
import org.polyfrost.polyplus.client.network.http.responses.BodySlot
import org.polyfrost.polyplus.client.render.PlayerRenderContext
import org.polyfrost.polyplus.client.utils.ClientPlatform
import java.util.UUID

/** The reference attachments use the same geometry in the live entity layer and the studio. */
internal object TitansPremium {
    private data class Trick(val nonce: Long, val started: Long)
    private val tricks = object : LinkedHashMap<UUID, Trick>(32, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<UUID, Trick>?) = size > 128
    }
    private data class Frame(val look: Selection, val premium: PremiumLook, val step: Long, val chest: Boolean, val running: Boolean)
    private val frames = AsyncRenderCache<Frame, List<DrawCall>>(64, 8, "badlion-cosmetic-effects")
    fun clear() { frames.clear(); tricks.clear() }

    fun appearance(owner: UUID, look: Selection): PremiumLook? {
        val remote = TitansService.remote.get(owner)
        val stage = if (owner == ClientPlatform.localPlayerUuid()) org.polyfrost.polyplus.client.gui.preview.TitansStudioPose.avatar()?.petStage ?: TitansService.premiumAccount?.petStage() ?: 1
            else remote?.premium()?.get("petStage")?.asInt ?: 1
        val p = PremiumLook.of(look, stage) ?: return null
        if (PlayerPreviewRenderer.isRenderingPreview()) return p.age((PreviewTimeline.seconds() * 1000).toInt() % 6000)
        if (p.petTrick() == "none") return p.age(6000)
        val nonce = look.trickNonce()
        val now = System.nanoTime()
        val origin = if (owner != ClientPlatform.localPlayerUuid()) remote?.received() ?: now else now
        val impliedStart = origin - p.trickAge() * 1_000_000L
        val previous = tricks[owner]
        val trick = Trick(nonce, if (previous?.nonce == nonce) minOf(impliedStart, previous.started) else impliedStart)
        tricks[owner] = trick
        val millis = ((now - trick.started) / 1_000_000).coerceIn(0, 6000).toInt()
        return p.age(millis / 50 * 50)
    }

    fun shared(owner: UUID, look: Selection): Selection {
        val p = appearance(owner, look) ?: return look
        if (p.petTrick() == "none") return look
        return look.withPremiumOption("trickAge", com.google.gson.JsonPrimitive(p.trickAge()))
    }

    fun running(owner: UUID, fallback: Boolean = false): Boolean {
        if (PlayerPreviewRenderer.isRenderingPreview()) return fallback
        val mc = Minecraft.getInstance()
        //? if > 1.8.9 {
        return mc.level?.getPlayerByUUID(owner)?.isSprinting ?: fallback
        //?} else {
        /*return mc.world?.players?.firstOrNull { it.uuid == owner }?.isSprinting ?: fallback
        *///?}
    }

    fun moving(owner: UUID, context: PlayerRenderContext): Boolean {
        if (context.walkAnimationSpeed > .05f) return true
        if (PlayerPreviewRenderer.isRenderingPreview()) return false
        val mc = Minecraft.getInstance()
        //? if > 1.8.9 {
        return (mc.level?.getPlayerByUUID(owner)?.deltaMovement?.horizontalDistanceSqr() ?: 0.0) > .001
        //?} else {
        /*val p = mc.world?.players?.firstOrNull { it.uuid == owner } ?: return false
        return p.velocityX * p.velocityX + p.velocityZ * p.velocityZ > .001
        *///?}
    }

    fun draws(owner: UUID, look: Selection, context: PlayerRenderContext, chest: Boolean, hidden: Set<BodySlot>): List<DrawCall> {
        if (!TitansQuality.secondaryEffects(owner)) return emptyList()
        val premium = appearance(owner, look) ?: return emptyList()
        val fps = TitansQuality.animationFps(owner)
        val step = (context.ageInTicks / 20.0 * fps).toLong()
        val key = Frame(look, premium, step, chest, running(owner, context.walkAnimationSpeed > .05f))
        val draws = frames.request(key.copy(premium = premium.age(0), step = 0), key) {
            PremiumAttachments.geometry(look, premium, step.toDouble() / fps, chest,
                true, key.running).flatMap { piece ->
                val anchor = if (piece.anchor() == "left_arm") PlayerModelBone.LEFT_ARM else PlayerModelBone.BODY
                TitansProcedural.parts(piece.mesh(), anchor).map {
                    DrawCall(it.model, it.texture, emptyMap(), 1f, translucent = it.translucent,
                        lightOverride = if (piece.fullbright()) 0xF000F0 else null)
                }
            }
        } ?: return emptyList()
        return draws.filter { draw ->
            val anchor = draw.model.attachments.firstOrNull()?.attachBone
            if (anchor == PlayerModelBone.LEFT_ARM) BodySlot.LeftHand !in hidden else BodySlot.Backpack !in hidden
        }
    }
}
