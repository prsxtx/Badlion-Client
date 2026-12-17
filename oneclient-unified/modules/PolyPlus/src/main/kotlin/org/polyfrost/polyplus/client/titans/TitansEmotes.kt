package org.polyfrost.polyplus.client.titans

import net.minecraft.client.Minecraft
import org.badlion.titans.geometry.EmoteClips
import org.joml.Vector3f
import org.joml.Vector3d
import org.polyfrost.polyplus.client.bedrock.geometry.PlayerModelBone
import org.polyfrost.polyplus.client.cosmetics.access.PlayerEmotesAccess
import org.polyfrost.polyplus.client.emotes.conditions.EmoteConditions
import org.polyfrost.polyplus.client.emotes.conditions.EmoteRules
import org.polyfrost.polyplus.client.gui.preview.PlayerPreviewRenderer
import org.polyfrost.polyplus.client.render.PolyPlayerModel as PlayerModel
import org.polyfrost.polyplus.client.utils.ClientPlatform
import java.util.UUID
import java.util.WeakHashMap

//? if > 1.8.9 {
import net.minecraft.client.model.geom.ModelPart
//?} else {
/*import net.minecraft.client.render.model.ModelPart
*///?}

/** Existing emote wheel and pose hooks use a reserved local ID range; PolyPlus IDs stay untouched. */
object TitansEmotes {
    private data class Playback(val id: String, val nonce: Long, val started: Long, val origin: Vector3d, val hurt: Int)
    @Volatile private var playing: Playback? = null
    private val originals = WeakHashMap<Any, Map<ModelPart, Vector3f>>()
    private var nonce = System.currentTimeMillis()

    @JvmStatic fun wheelId(id: String): Int? = EmoteClips.IDS.indexOf(id).takeIf { it >= 0 }?.let { -10_000 - it }
    @JvmStatic fun id(entry: Int): String? = EmoteClips.IDS.getOrNull(-10_000 - entry)
    @JvmStatic fun name(entry: Int): String? = id(entry)?.let { org.badlion.titans.cosmetics.CosmeticCatalog.get("emote", it)?.label() }

    @JvmStatic fun play(id: String): Boolean {
        if (id !in EmoteClips.IDS) return false
        val player = Minecraft.getInstance().player ?: return false
        (player as? PlayerEmotesAccess)?.`polyplus$emoteController`()?.stop()
        val at = position()
        nonce = maxOf(nonce + 1, System.currentTimeMillis())
        playing = Playback(id, nonce, System.nanoTime(), at, hurt())
        TitansService.lookChanged()
        return true
    }

    @JvmStatic fun stop() { if (playing != null) { playing = null; TitansService.lookChanged() } }

    fun tick() {
        val current = playing ?: return
        val player = Minecraft.getInstance().player
        val interrupted = player == null || !EmoteConditions.allows(player, EmoteRules.DEFAULT)
            //? if > 1.8.9 {
            || player.isUsingItem
            //?} else {
            /*|| player.hasItemInUse()
            *///?}
        if (interrupted || age(current) >= 6000 || position().distanceSquared(current.origin) > .025 || hurt() > current.hurt) stop()
    }

    fun shared(look: org.badlion.titans.cosmetics.Selection): org.badlion.titans.cosmetics.Selection {
        val active = playing?.takeIf { age(it) < 6000 }
            ?: return if (look.wardrobeId("emote") == null) look else look.withId("emote", null)
        return look.withId("emote", active.id).withWardrobeLong("emoteNonce", active.nonce).withWardrobeNumber("emoteAge", age(active))
    }

    private fun playback(owner: UUID): Pair<String, Int>? {
        if (PlayerPreviewRenderer.isRenderingPreview()) {
            val preview = org.polyfrost.polyplus.client.gui.preview.TitansStudioPose.avatar()?.look ?: TitansService.preview
            preview?.wardrobeId("emote")?.let { return it to preview.wardrobeNumber("emoteAge") }
            if (org.polyfrost.polyplus.client.gui.preview.TitansStudioPose.scene != null) return null
        }
        if (owner == ClientPlatform.localPlayerUuid()) return playing?.takeIf { age(it) < 6000 }?.let { it.id to age(it) }
        if (TitansService.profile(owner) == null) return null
        val remote = TitansService.remote.get(owner) ?: return null
        val id = remote.selection().wardrobeId("emote") ?: return null
        return (id to remote.emoteAge()).takeIf { it.second < 6000 }
    }

    @JvmStatic fun reset(model: Any) { originals.remove(model)?.forEach { (part, rotation) -> rotation(part, rotation) } }

    @JvmStatic fun apply(model: PlayerModel, owner: UUID): Boolean {
        val clip = playback(owner) ?: return false
        val sample = EmoteClips.sample(clip.first, clip.second)
        if (sample.isEmpty()) return false
        reset(model)
        val saved = LinkedHashMap<ModelPart, Vector3f>()
        for (value in sample) {
            val bone = PlayerModelBone.fromBedrockNameOrNull(value.bone()) ?: continue
            val part = bone.resolve(model)
            saved.putIfAbsent(part, rotation(part))
            val rotation = rotation(part)
            val index = when (value.axis()) { "xRot" -> 0; "yRot" -> 1; else -> 2 }
            rotation.setComponent(index, value.value() + if (value.relative()) rotation.get(index) else 0f)
            rotation(part, rotation)
        }
        for (bone in PlayerModelBone.entries) {
            val source = bone.resolve(model)
            if (source !in saved) continue
            val target = if (bone == PlayerModelBone.HEAD) model.hat else bone.overlayPart(model) ?: continue
            saved.putIfAbsent(target, rotation(target)); rotation(target, rotation(source))
        }
        originals[model] = saved
        return true
    }

    //? if >= 1.21.4 {
    @JvmStatic fun applyForEntity(model: PlayerModel, entityId: Int): Boolean {
        val owner = if (PlayerPreviewRenderer.previewEquipment(entityId) != null) PlayerPreviewRenderer.previewTitansOwner(entityId)
            else Minecraft.getInstance().level?.getEntity(entityId)?.uuid
        return owner != null && apply(model, owner)
    }
    //?}

    private fun age(value: Playback): Int = ((System.nanoTime() - value.started) / 1_000_000).coerceIn(0, 6000).toInt()
    private fun position(): Vector3d {
        val player = Minecraft.getInstance().player ?: return Vector3d()
        //? if > 1.8.9 {
        return Vector3d(player.x, player.y, player.z)
        //?} else {
        /*return Vector3d(player.x, player.y, player.z)
        *///?}
    }
    private fun hurt(): Int {
        val player = Minecraft.getInstance().player ?: return 0
        //? if > 1.8.9 {
        return player.hurtTime
        //?} else {
        /*return player.damagedTimer
        *///?}
    }
    private fun rotation(part: ModelPart): Vector3f =
        //? if > 1.8.9 {
        Vector3f(part.xRot, part.yRot, part.zRot)
        //?} else {
        /*Vector3f(part.rotationX, part.rotationY, part.rotationZ)
        *///?}

    private fun rotation(part: ModelPart, value: Vector3f) {
        //? if > 1.8.9 {
        part.xRot = value.x; part.yRot = value.y; part.zRot = value.z
        //?} else {
        /*part.rotationX = value.x; part.rotationY = value.y; part.rotationZ = value.z
        *///?}
    }
}
