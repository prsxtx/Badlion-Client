package org.polyfrost.polyplus.client.titans

import net.minecraft.resources.Identifier
import org.badlion.titans.cosmetics.Selection
import org.badlion.titans.cosmetics.PremiumLook
import org.badlion.titans.cosmetics.AsyncRenderCache
import org.badlion.titans.geometry.AppearanceGeometry
import org.badlion.titans.geometry.MeshBuffer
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
import org.polyfrost.polyplus.client.gui.preview.PlayerPreviewRenderer
import org.polyfrost.polyplus.client.gui.preview.TitansStudioPose
import java.util.UUID

/** Per-face color and alpha survive the common CPU mesh; no game-version geometry branches. */
internal object TitansProcedural {
    private data class Frame(val kind: String, val id: String, val step: Long, val sleeping: Boolean, val running: Boolean, val emote: Boolean, val fps: Int, val premium: PremiumLook? = null)
    internal data class Part(val model: BedrockEffectModel, val texture: Identifier, val translucent: Boolean)
    internal data class Surface(val mesh: BedrockMesh, val texture: Identifier, val translucent: Boolean)
    private val frames = AsyncRenderCache<Frame, List<Part>>(96, 8, "badlion-cosmetic-geometry")
    private val lastMotion = object : LinkedHashMap<UUID, Float>(32, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<UUID, Float>?) = size > 256
    }
    fun clear() { frames.clear(); lastMotion.clear() }

    fun pet(owner: UUID, look: Selection, context: PlayerRenderContext, chest: Boolean, helmet: Boolean, hidden: Set<BodySlot>): List<DrawCall> {
        val id = look.wardrobeId("companion") ?: return emptyList()
        if (BodySlot.Shoulder in hidden) return emptyList()
        val moving = TitansPremium.moving(owner, context)
        val premium = TitansPremium.appearance(owner, look)
        val emote = look.wardrobeId("emote") != null && look.wardrobeNumber("emoteAge") < 6000
        if (moving || emote || owner !in lastMotion || context.ageInTicks < (lastMotion[owner] ?: 0f)) lastMotion[owner] = context.ageInTicks
        val studioSleep = PlayerPreviewRenderer.isRenderingPreview() && TitansStudioPose.scene?.motion == TitansStudioPose.Motion.SLEEP
        val sleeping = look.petAnimations() && (studioSleep || context.ageInTicks - (lastMotion[owner] ?: context.ageInTicks) > 100f || premium?.let { it.petTrick() == "sleep" && it.trickAge() < 6000 } == true)
        val seconds = if (look.petAnimations()) context.ageInTicks / 20.0 else 0.0
        val fps = TitansQuality.animationFps(owner)
        val key = Frame("pet", id, (seconds * fps).toLong(), sleeping, TitansPremium.running(owner, moving) && look.petAnimations(), emote && look.petAnimations(), fps, premium)
        val parts = frames.request(key.copy(step = 0, premium = premium?.age(0)), key) { parts(AppearanceGeometry.pet(id, key.step.toDouble() / key.fps, -1, sleeping, key.running, key.emote, premium), PlayerModelBone.BODY) } ?: return emptyList()
        val size = look.size("companion") / 100f
        val clearance = if (chest || helmet) .0625f else 0f
        val x = (if (look.leftShoulder()) -1 else 1) * (.36f + clearance + look.styleNumber("petOffset", 0) / 100f + maxOf(0f, size - 1f) * .12f)
        val y = -.13f - clearance - look.styleNumber("petHeight", 0) / 100f
        val sample = mapOf("procedural" to BoneTransform(position = Vector3f(x * 16f, -y * 16f, 0f), scale = Vector3f(size)))
        val color = 0xFF000000.toInt() or look.styleNumber("petColor", 0xFFFFFF)
        return parts.map { DrawCall(it.model, it.texture, sample, 1f, color, it.translucent) }
    }

    fun wings(look: Selection, context: PlayerRenderContext, chest: Boolean, hidden: Set<BodySlot>): List<DrawCall> {
        return wings(null, look, context, chest, hidden)
    }
    fun wings(owner: UUID?, look: Selection, context: PlayerRenderContext, chest: Boolean, hidden: Set<BodySlot>): List<DrawCall> {
        val id = look.id("wings") ?: return emptyList()
        if (BodySlot.Wings in hidden) return emptyList()
        val seconds = context.ageInTicks / 20.0 * look.number("wingsSpeed") / 100.0
        val fps = TitansQuality.animationFps(owner)
        val key = Frame("wings", id, (seconds * fps).toLong(), false, false, false, fps)
        val parts = frames.request(key.copy(step = 0), key) { parts(AppearanceGeometry.wings(id, key.step.toDouble() / key.fps), PlayerModelBone.BODY) } ?: return emptyList()
        val sample = mapOf("procedural" to BoneTransform(position = Vector3f(0f, -.26f * 16f, (.24f + if (chest) 1.5f / 16f else 0f) * 16f), scale = Vector3f(look.size("wings") / 100f)))
        val color = 0xFF000000.toInt() or look.wardrobeNumber("wingsColor")
        return parts.map { DrawCall(it.model, it.texture, sample, 1f, color, it.translucent) }
    }

    internal fun parts(buffer: MeshBuffer, anchor: PlayerModelBone): List<Part> = surfaces(buffer).map {
        Part(BedrockEffectModel.fromMesh("procedural", it.mesh, anchor), it.texture, it.translucent)
    }

    internal fun surfaces(buffer: MeshBuffer): List<Surface> = buffer.faces()
        .groupBy { it.texture() to (it.color() ushr 24 != 255) }
        .map { (material, faces) ->
            val quads = faces.mapNotNull { face ->
                val vertices = listOf(face.a(), face.b(), face.c(), face.d())
                val normal = face.b().position().subtract(face.a().position()).cross(face.c().position().subtract(face.a().position())).normalize()
                if (normal.length() < .5) return@mapNotNull null
                val v = vertices.map { BedrockMeshVertex((it.position().x * 16).toFloat(), (it.position().y * 16).toFloat(), (it.position().z * 16).toFloat(), it.u(), it.v()) }
                BedrockQuad(v[0], v[1], v[2], v[3], normal.x.toFloat(), normal.y.toFloat(), normal.z.toFloat(), meshColor = face.color())
            }
            Surface(BedrockMesh.fromQuads(quads), Identifier.fromNamespaceAndPath("adin", material.first.substring(5)), material.second)
        }
}
