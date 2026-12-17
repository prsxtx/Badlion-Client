package org.polyfrost.polyplus.client.titans

import net.minecraft.client.Minecraft
import org.badlion.titans.cosmetics.CosmeticCatalog
import org.badlion.titans.cosmetics.AsyncRenderCache
import org.badlion.titans.geometry.ItemGeometry
import org.polyfrost.polyplus.client.PolyPlusClient
import org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig as Options
import org.polyfrost.polyplus.client.gui.preview.PlayerPreviewRenderer
import org.polyfrost.polyplus.client.gui.preview.PreviewTimeline
import org.polyfrost.polyplus.client.utils.ClientPlatform
import org.polyfrost.polyplus.client.bedrock.render.BedrockMesh
import org.polyfrost.polyplus.client.render.PoseStack
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
//? if > 1.8.9 {
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.entity.LivingEntity
//?} else {
/*import net.minecraft.item.ItemStack
import net.minecraft.item.Items
import net.minecraft.entity.living.LivingEntity
import net.minecraft.entity.living.player.PlayerEntity
import net.minecraft.client.render.platform.GlStateManager
import org.polyfrost.polyplus.client.render.VertexConsumer
import org.lwjgl.opengl.GL11
*///?}

/** Only meshes are replaced. Stack identity, use, damage, slots, actions and native hand transforms stay intact. */
object TitansItems {
    internal data class Key(val kind: String, val id: String, val material: String, val pull: Int, val frame: Int, val color: Int, val display: Boolean, val size: Int = 100)
    class Appearance internal constructor(internal val surfaces: List<TitansProcedural.Surface>, internal val glint: List<BedrockMesh>, val bounds: Array<org.joml.Vector3f>, val animated: Boolean, val shield: Boolean = false)
    private data class Context(val owner: UUID?, val display: Boolean, val pull: Int, val light: Int)
    private val contexts = ThreadLocal.withInitial { java.util.ArrayDeque<Context>() }
    // ArrayDeque cannot hold null; keep one stack frame object instead.
    private data class Frame(val appearance: Appearance?)
    private val frames = ThreadLocal.withInitial { java.util.ArrayDeque<Frame>() }
    private val cache = AsyncRenderCache<Key, Appearance>(96, 8, "badlion-item-geometry")
    fun clear() { cache.clear() }
    private val started = System.nanoTime()

    @JvmStatic fun push(owner: LivingEntity?, stack: ItemStack, display: Boolean) {
        var pull = 0
        //? if > 1.8.9 {
        if (owner?.isUsingItem == true && owner.useItem === stack && stack.item == Items.BOW) {
            val ticks = stack.getUseDuration(owner) - owner.useItemRemainingTicks
            pull = if (ticks >= 18) 3 else if (ticks >= 10) 2 else 1
        }
        val light = 0xF000F0
        //?} else {
        /*if (owner is PlayerEntity && owner.itemInUse === stack && stack.item == Items.BOW) {
            val ticks = stack.useDuration - owner.itemUseTimer
            pull = if (ticks >= 18) 3 else if (ticks >= 10) 2 else 1
        }
        val light = if (display) 0xF000F0 else owner?.getLightLevel(1f) ?: 0xF000F0
        *///?}
        contexts.get().addLast(Context(owner?.uuid, display, pull, light))
    }
    @JvmStatic fun pop() { contexts.get().removeLast(); if (contexts.get().isEmpty()) contexts.remove() }
    @JvmStatic fun begin(stack: ItemStack, display: Boolean) {
        val context = contexts.get().peekLast()
        frames.get().addLast(Frame(resolve(stack, context?.owner, context?.display ?: display, context?.pull ?: 0)))
    }
    @JvmStatic fun end() { frames.get().removeLast(); if (frames.get().isEmpty()) frames.remove() }
    private fun current(): Appearance? = frames.get().peekLast()?.appearance
    @JvmStatic fun forEntity(stack: ItemStack, owner: LivingEntity?, display: Boolean): Appearance? {
        push(owner, stack, display)
        try { val context = contexts.get().peekLast(); return resolve(stack, context.owner, context.display, context.pull) }
        finally { pop() }
    }

    @JvmStatic fun resolve(stack: ItemStack, owner: UUID?, display: Boolean, pull: Int): Appearance? {
        //? if > 1.8.9
        if (stack.item == Items.SHIELD) return TitansShields.heldAppearance(owner ?: ClientPlatform.localPlayerUuid())
        if (!Options.titansItemModels || display && !Options.titansItemsInInventory) return null
        val material = when (stack.item) {
            Items.WOODEN_SWORD -> "wood"; Items.STONE_SWORD -> "stone"; Items.GOLDEN_SWORD -> "gold"
            Items.IRON_SWORD -> "iron"; Items.DIAMOND_SWORD -> "diamond"
            //? if > 1.8.9
            Items.NETHERITE_SWORD -> "netherite"
            else -> if (stack.item == Items.BOW) "bow" else return null
        }
        val look = TitansService.profile(owner ?: ClientPlatform.localPlayerUuid()) ?: return null
        val kind = if (material == "bow") "bow" else "sword"
        val id = look.wardrobeId(kind) ?: return null
        val entry = CosmeticCatalog.get(kind, id) ?: return null
        val seconds = if (PlayerPreviewRenderer.isRenderingPreview()) PreviewTimeline.seconds() else (System.nanoTime() - started) / 1e9
        val frameCount = ItemGeometry.frames(entry)
        val key = Key(kind, id, material, pull.coerceIn(0, 3), ((seconds * 10).toLong() % frameCount).toInt(), if (entry.tintable()) look.wardrobeNumber("itemColor") else 0xFFFFFF, display, if (display) 100 else look.size(kind))
        return cache.request(key.copy(frame = 0), key, TitansQuality.priority(owner)) {
                val mesh = ItemGeometry.mesh(key.kind, key.id, key.material, key.pull, key.frame, key.color, key.display, key.size)
                val surfaces = TitansProcedural.surfaces(mesh)
                val vertices = mesh.faces().flatMap { listOf(it.a().position(), it.b().position(), it.c().position(), it.d().position()) }
                val lo = org.joml.Vector3f(Float.POSITIVE_INFINITY); val hi = org.joml.Vector3f(Float.NEGATIVE_INFINITY)
                for (point in vertices) { val v = org.joml.Vector3f(point.x.toFloat(), point.y.toFloat(), point.z.toFloat()); lo.min(v); hi.max(v) }
                val bounds = (0..7).map { index -> org.joml.Vector3f(if (index and 1 == 0) lo.x else hi.x, if (index and 2 == 0) lo.y else hi.y, if (index and 4 == 0) lo.z else hi.z) }.toTypedArray()
                Appearance(surfaces, surfaces.map { surface -> BedrockMesh.fromQuads(surface.mesh.quads.map { it.copy(meshColor = -1) }) }, bounds, frameCount > 1)
        }
    }

    //? if = 1.21.1 {
    /*@JvmStatic fun renderModern(pose: PoseStack, buffers: net.minecraft.client.renderer.MultiBufferSource, light: Int, overlay: Int, foil: Boolean): Boolean {
        val appearance = current() ?: return false
        pose.pushPose()
        try {
            // The 1.21.1 shield renderer owns this transform inside renderByItem.
            if (appearance.shield) pose.scale(1f, -1f, -1f)
            for (surface in appearance.surfaces) {
                val type = net.minecraft.client.renderer.RenderType.entityCutoutNoCull(surface.texture)
                val consumer = net.minecraft.client.renderer.entity.ItemRenderer.getFoilBuffer(buffers, type, true, foil)
                surface.mesh.render(pose.last(), consumer, light, overlay)
            }
        } finally { pose.popPose() }
        return true
    }
    *///?}
    //? if = 1.8.9 {
    /*@JvmStatic fun renderLegacy(glint: Boolean, color: Int): Boolean {
        val appearance = current() ?: return false
        val bound = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D)
        val light = contexts.get().peekLast()?.light ?: 0xF000F0
        try {
            val pose = PoseStack().last()
            for ((index, surface) in appearance.surfaces.withIndex()) {
                if (glint) VertexConsumer.drawBound(false) { appearance.glint[index].render(pose, it, light, 0, color) }
                else VertexConsumer.draw(surface.texture, surface.translucent) { surface.mesh.render(pose, it, light, 0) }
            }
        } finally { GlStateManager.bindTexture(bound) }
        return true
    }
    *///?}
}
