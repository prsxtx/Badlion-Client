package org.polyfrost.polyplus.client.titans

import net.minecraft.client.Minecraft
import org.badlion.titans.cosmetics.Selection
import org.badlion.titans.geometry.AppearanceGeometry
import org.badlion.titans.geometry.CapeFrames
import org.badlion.titans.cosmetics.AsyncRenderCache
import org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig as Options
import org.polyfrost.polyplus.client.bedrock.geometry.PlayerModelBone
import org.polyfrost.polyplus.client.bedrock.playback.BoneTransform
import org.polyfrost.polyplus.client.bedrock.render.BedrockAttachedModelRenderer.DrawCall
import org.polyfrost.polyplus.client.gui.preview.PlayerPreviewRenderer
import org.polyfrost.polyplus.client.network.http.responses.BodySlot
import java.util.UUID

//? if > 1.8.9 {
import net.minecraft.world.entity.HumanoidArm
import net.minecraft.world.item.Items
//?}

/** Adin's cosmetic occupies the opposite arm whenever neither hand holds a real shield. */
internal object TitansShields {
    private data class Key(val model: String, val left: Boolean, val sizePercent: Int, val detail: Int)
    private val models = AsyncRenderCache<Key, List<TitansProcedural.Part>>(64, 4, "badlion-shield-geometry")
    fun clear() {
        models.clear()
        //? if > 1.8.9
        held.clear()
    }

    //? if > 1.8.9 {
    private data class Held(val model: String, val size: Int)
    private data class HeldMesh(val surface: TitansProcedural.Surface, val bounds: Array<org.joml.Vector3f>)
    private val held = AsyncRenderCache<Held, HeldMesh>(64, 4, "badlion-held-shield-geometry")

    internal fun heldAppearance(owner: UUID): TitansItems.Appearance? {
        if (!Options.titansShowShields) return null
        val look = TitansService.profile(owner) ?: return null
        val id = look.id("shield") ?: return null
        val model = CapeFrames.shieldModel(id) ?: return null
        val texture = TitansCapes.shieldTexture(owner, look) ?: return null
        val size = look.size("shield")
        val geometryKey = Held(model, size)
        val geometry = held.request(geometryKey, geometryKey) {
            val buffer = AppearanceGeometry.heldShield(model, size)
            val surface = TitansProcedural.surfaces(buffer).single()
            val min = org.joml.Vector3f(Float.POSITIVE_INFINITY)
            val max = org.joml.Vector3f(Float.NEGATIVE_INFINITY)
            for (face in buffer.faces()) for (vertex in listOf(face.a(), face.b(), face.c(), face.d())) {
                val p = vertex.position()
                val point = org.joml.Vector3f(p.x.toFloat(), p.y.toFloat(), p.z.toFloat())
                min.min(point); max.max(point)
            }
            HeldMesh(surface, Array(8) { i -> org.joml.Vector3f(if (i and 1 == 0) min.x else max.x,
                if (i and 2 == 0) min.y else max.y, if (i and 4 == 0) min.z else max.z) })
        } ?: return null
        return TitansItems.Appearance(listOf(geometry.surface.copy(texture = texture)), listOf(geometry.surface.mesh), geometry.bounds, true, true)
    }
    //?}

    fun draws(owner: UUID, look: Selection, chest: Boolean, hidden: Set<BodySlot>): List<DrawCall> {
        if (!Options.titansShowShields) return emptyList()
        val id = look.id("shield") ?: return emptyList()
        val model = CapeFrames.shieldModel(id) ?: return emptyList()
        val left = freeArm(owner) ?: return emptyList()
        if ((if (left) BodySlot.LeftHand else BodySlot.RightHand) in hidden) return emptyList()
        val texture = TitansCapes.shieldTexture(owner, look) ?: return emptyList()
        val key = Key(model, left, look.size("shield"), TitansQuality.detail(owner))
        val parts = models.request(key, key) { TitansProcedural.parts(AppearanceGeometry.shield(id, left, key.sizePercent, key.detail), if (left) PlayerModelBone.LEFT_ARM else PlayerModelBone.RIGHT_ARM) } ?: return emptyList()
        val sample = if (chest) mapOf("procedural" to BoneTransform(
            position = org.joml.Vector3f(if (left) -1f else 1f, 0f, 0f))) else emptyMap()
        return parts.map { DrawCall(it.model, texture, sample, 1f) }
    }

    private fun freeArm(owner: UUID): Boolean? {
        if (PlayerPreviewRenderer.isRenderingPreview()) {
            //? if > 1.8.9
            if (org.polyfrost.polyplus.client.gui.preview.TitansStudioPose.scene?.motion == org.polyfrost.polyplus.client.gui.preview.TitansStudioPose.Motion.BLOCK) return null
            return true
        }
        //? if > 1.8.9 {
        val player = Minecraft.getInstance().level?.getPlayerByUUID(owner) ?: return null
        if (player.offhandItem.item == Items.SHIELD || player.mainHandItem.item == Items.SHIELD || player.isSpectator) return null
        return player.mainArm == HumanoidArm.RIGHT
        //?} else {
        /*return true
        *///?}
    }
}
