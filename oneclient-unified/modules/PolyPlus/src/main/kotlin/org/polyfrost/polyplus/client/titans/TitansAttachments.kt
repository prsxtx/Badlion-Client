package org.polyfrost.polyplus.client.titans

import net.minecraft.resources.Identifier
import org.badlion.titans.cosmetics.CosmeticCatalog
import org.badlion.titans.cosmetics.HatPlacement
import org.badlion.titans.cosmetics.ObjMesh
import org.badlion.titans.cosmetics.Selection
import org.badlion.titans.cosmetics.AsyncRenderCache
import org.joml.Vector3f
import org.polyfrost.polyplus.client.bedrock.geometry.PlayerModelBone
import org.polyfrost.polyplus.client.bedrock.model.BedrockEffectModel
import org.polyfrost.polyplus.client.bedrock.playback.BoneTransform
import org.polyfrost.polyplus.client.bedrock.render.BedrockAttachedModelRenderer.DrawCall
import org.polyfrost.polyplus.client.bedrock.render.BedrockMesh
import org.polyfrost.polyplus.client.bedrock.render.BedrockMeshVertex
import org.polyfrost.polyplus.client.bedrock.render.BedrockQuad
import org.polyfrost.polyplus.client.network.http.responses.BodySlot
import org.polyfrost.polyplus.client.render.PlayerRenderContext
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.sin
import kotlin.math.sqrt

/** Bundled Titans attachments run through PolyPlus' existing all-version layer and preview. */
object TitansAttachments {
    private data class Key(val model: String, val anchor: PlayerModelBone, val helmet: Boolean, val size: Int, val detail: Int)
    private val models = AsyncRenderCache<Key, BedrockEffectModel>(64, 8, "badlion-hat-geometry")
    private val textures = ConcurrentHashMap<String, Identifier>()
    fun clear() { models.clear(); textures.clear() }

    fun has(id: UUID?): Boolean = id != null && TitansService.profile(id)?.let { it.hasPremium() || it.wardrobeId("hat") != null || it.wardrobeId("companion") != null || it.id("wings") != null || it.id("shield") != null || it.id("cape") != null && TitansCloth.enabled(id) } == true

    fun occupied(id: UUID?): Set<BodySlot> {
        val look = id?.let(TitansService::profile) ?: return emptySet()
        val slots = mutableSetOf<BodySlot>()
        val hat = CosmeticCatalog.get("hat", look.wardrobeId("hat"))
        if (hat?.model() != null) slots += if (hat.anchor() == "body") BodySlot.Backpack else BodySlot.Hat
        if (look.wardrobeId("companion") != null) slots += BodySlot.Shoulder
        if (look.id("wings") != null) slots += BodySlot.Wings
        return slots
    }

    fun draws(id: UUID?, context: PlayerRenderContext, chest: Boolean, helmet: Boolean, hidden: Set<BodySlot>): List<DrawCall> {
        val look = id?.let(TitansService::profile) ?: return emptyList()
        return drawAppearance(id, look, context, chest, helmet, hidden, TitansCloth.drawsForLook(id, look, context, chest, hidden))
    }

    fun drawAppearance(
        id: UUID, look: Selection, context: PlayerRenderContext, chest: Boolean, helmet: Boolean,
        hidden: Set<BodySlot>, cloth: List<DrawCall>,
    ): List<DrawCall> {
        return AsyncRenderCache.withPriority(TitansQuality.priority(id)) { buildList {
            addAll(hat(id, look, context, chest, helmet, hidden))
            addAll(TitansProcedural.pet(id, look, context, chest, helmet, hidden))
            addAll(TitansProcedural.wings(id, look, context, chest, hidden))
            addAll(TitansShields.draws(id, look, chest, hidden))
            addAll(cloth)
            addAll(TitansPremium.draws(id, look, context, chest, hidden))
        } }
    }

    private fun hat(owner: UUID, look: Selection, context: PlayerRenderContext, chest: Boolean, helmet: Boolean, hidden: Set<BodySlot>): List<DrawCall> {
        val hat = CosmeticCatalog.get("hat", look.wardrobeId("hat")) ?: return emptyList()
        val resource = hat.model() ?: return emptyList()
        val body = hat.anchor() == "body"
        val slot = if (body) BodySlot.Backpack else BodySlot.Hat
        if (slot in hidden) return emptyList()
        val anchor = if (body) PlayerModelBone.BODY else PlayerModelBone.HEAD
        val model = model(Key(resource, anchor, anchor == PlayerModelBone.HEAD && helmet, look.size("hat"), TitansQuality.detail(owner))) ?: return emptyList()
        val fps = TitansQuality.animationFps(owner)
        val seconds = kotlin.math.floor(context.ageInTicks / 20.0 * fps) / fps
        val frame = hat.frame(seconds) ?: return emptyList()
        val texture = textures.computeIfAbsent(frame) { Identifier.fromNamespaceAndPath("adin", it.substring(5)) }
        val y = if (body) { if (resource.contains("bunnytail")) .7f else .16f } else 0f
        val bob = if (resource.contains("halo")) sin(seconds * 2).toFloat() * .018f else 0f
        val z = if (body) .17f + (if (chest) 2f else .25f) / 16f else 0f
        val helmetLift = if (!body && helmet) (100 - look.size("hat")).coerceAtLeast(0) * .015f else 0f
        val sample = mapOf("attachment" to BoneTransform(position = Vector3f(
            look.hatPosition("x").toFloat(), -(y + bob) * 16f + look.hatPosition("y") + helmetLift, z * 16f + look.hatPosition("z"))))
        return listOf(DrawCall(model, texture, sample, 1f, 0xFF000000.toInt() or if (hat.tintable()) look.wardrobeNumber("hatColor") else 0xFFFFFF))
    }

    private fun model(key: Key): BedrockEffectModel? {
        return models.request(key, key) {
            try {
                val vertices = ObjMesh.get(key.model, key.detail).vertices()
                val fit = HatPlacement.of(key.model, key.anchor == PlayerModelBone.HEAD, key.helmet)
                val size = key.size / 100f
                val sx = fit.width() * size
                val sy = fit.height() * size
                val sz = fit.depth() * size
                val quads = vertices.chunked(4).map { face ->
                    val converted = face.map {
                        BedrockMeshVertex(
                            it.x() * sx * 16f, (it.y() * sy + fit.y()) * 16f,
                            (it.z() * sz + fit.z()) * 16f, it.u(), it.v(),
                        )
                    }
                    val first = face.first()
                    val nx = first.nx() / sx; val ny = first.ny() / sy; val nz = first.nz() / sz
                    val length = sqrt(nx * nx + ny * ny + nz * nz)
                    BedrockQuad(converted[0], converted[1], converted[2], converted[3], nx / length, ny / length, nz / length)
                }
                BedrockEffectModel.fromMesh("attachment", BedrockMesh.fromQuads(quads), key.anchor)
            } catch (error: Exception) {
                org.apache.logging.log4j.LogManager.getLogger("Titans Cosmetics").warn("Cannot load bundled attachment {}", key.model, error)
                throw error
            }
        }
    }
}
