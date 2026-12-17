package org.polyfrost.polyplus.client.titans

import net.minecraft.client.Minecraft
import org.badlion.titans.cosmetics.HologramText
import org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig as Options
import org.polyfrost.polyplus.client.gui.preview.PlayerPreviewRenderer
import org.polyfrost.polyplus.client.utils.ClientPlatform
import java.util.UUID
//? if > 1.8.9 {
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.Style
//?} else {
/*import net.minecraft.entity.Entity
import net.minecraft.client.render.platform.GlStateManager
import org.lwjgl.opengl.GL11
*///?}

/** Renders equipped cosmetic text through the existing nameplate hook. */
object TitansHolograms {
    private val rendering = ThreadLocal.withInitial { false }
    private data class Key(val raw: String, val effect: String, val primary: Int, val secondary: Int, val frame: Long)
    private val cache = object : LinkedHashMap<Key, List<HologramText.Glyph>>(32, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, List<HologramText.Glyph>>?) = size > 256
    }
    @JvmStatic fun isRendering(): Boolean = rendering.get()
    @JvmStatic fun enter() { rendering.set(true) }
    @JvmStatic fun exit() { rendering.remove() }

    private fun petName(owner: UUID): Pair<String, Int>? {
        if (PlayerPreviewRenderer.isRenderingPreview()) return null
        val look = TitansService.profile(owner) ?: return null
        val appearance = org.badlion.titans.cosmetics.PremiumLook.of(look, 1) ?: return null
        if (appearance.petName().isBlank() || look.wardrobeId("companion") == null && appearance.secondPet() == null) return null
        return appearance.petName() to appearance.secondary()
    }

    private fun glyphs(owner: UUID): List<HologramText.Glyph>? {
        if (!Options.titansHolograms || PlayerPreviewRenderer.isRenderingPreview()) return null
        if (owner == ClientPlatform.localPlayerUuid() && !Options.titansOwnHologram) return null
        val look = TitansService.profile(owner) ?: return null
        val raw = look.id("hologram") ?: return null
        return runCatching {
            val premium = look.json().get("premium").takeUnless { it.isJsonNull }?.asJsonObject
            val effect = premium?.get("hologramEffect")?.asString ?: "none"
            val primary = premium?.get("primary")?.asInt ?: 0xFFD369
            val secondary = premium?.get("secondary")?.asInt ?: 0x76D7FF
            val frame = if (effect == "none" || HologramText.hasInlineColors(raw)) 0L else System.nanoTime() / 100_000_000
            val key = Key(raw, effect, primary, secondary, frame)
            cache.getOrPut(key) { HologramText.effect(raw, effect, primary, secondary, frame / 10.0) }
        }.getOrNull()
    }

    //? if > 1.8.9 {
    @JvmStatic fun component(owner: UUID): Component? {
        val glyphs = glyphs(owner) ?: return null
        val result = Component.empty()
        for (glyph in glyphs) result.append(Component.literal(glyph.text()).setStyle(Style.EMPTY
            .withColor(glyph.color()).withBold(glyph.bold()).withItalic(glyph.italic())
            .withUnderlined(glyph.underline()).withStrikethrough(glyph.strike())))
        return result.takeIf { glyphs.isNotEmpty() }
    }

    @JvmStatic fun forEntityId(id: Int): Component? = Minecraft.getInstance().level?.getEntity(id)?.uuid?.let(::component)
    @JvmStatic fun petNameComponent(owner: UUID): Component? = petName(owner)?.let { (name, color) ->
        Component.literal(name).setStyle(Style.EMPTY.withColor(color))
    }
    @JvmStatic fun petNameForEntity(id: Int): Component? = Minecraft.getInstance().level?.getEntity(id)?.uuid?.let(::petNameComponent)
    //?} else {
    /*@JvmStatic fun renderLegacy(entity: Entity, name: String, x: Double, y: Double, z: Double, maxDistance: Int) {
        if (entity.isInvisible || name.replace(Regex("§."), "") != entity.displayName.string) return
        val glyphs = glyphs(entity.uuid)
        val pet = petName(entity.uuid)
        if (glyphs == null && pet == null) return
        val mc = Minecraft.getInstance()
        val dispatcher = mc.entityRenderDispatcher
        if (dispatcher.squaredDistanceToCamera(entity.x, entity.y, entity.z) > maxDistance.toDouble() * maxDistance) return
        val font = mc.textRenderer
        val width = glyphs.orEmpty().sumOf { font.getWidth(it.legacyText()) }
        val lighting = GL11.glIsEnabled(GL11.GL_LIGHTING)
        val depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST)
        val blend = GL11.glIsEnabled(GL11.GL_BLEND)
        val alpha = GL11.glIsEnabled(GL11.GL_ALPHA_TEST)
        val writes = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK)
        val srcRgb = GL11.glGetInteger(0x80C9); val dstRgb = GL11.glGetInteger(0x80C8)
        val srcAlpha = GL11.glGetInteger(0x80CB); val dstAlpha = GL11.glGetInteger(0x80CA)
        GlStateManager.pushMatrix()
        try {
            GlStateManager.translated(x, y + entity.height + .79, z)
            GlStateManager.rotatef(-dispatcher.cameraYaw, 0f, 1f, 0f)
            GlStateManager.rotatef(dispatcher.cameraPitch, 1f, 0f, 0f)
            GlStateManager.scalef(-.02666667f, -.02666667f, .02666667f)
            GlStateManager.disableLighting(); GlStateManager.enableDepthTest(); GlStateManager.depthMask(false)
            GlStateManager.enableBlend(); GlStateManager.blendFuncSeparate(770, 771, 1, 0)
            var left = -width / 2f
            for (glyph in glyphs.orEmpty()) {
                val text = glyph.legacyText()
                font.draw(text, left, 0f, 0xFF000000.toInt() or glyph.color(), true)
                left += font.getWidth(text)
            }
            pet?.let { (label, color) -> font.draw(label, -font.getWidth(label) / 2f - 12f, 23f, 0xFF000000.toInt() or color, true) }
        } finally {
            GlStateManager.popMatrix()
            if (lighting) GlStateManager.enableLighting() else GlStateManager.disableLighting()
            if (depth) GlStateManager.enableDepthTest() else GlStateManager.disableDepthTest()
            if (blend) GlStateManager.enableBlend() else GlStateManager.disableBlend()
            if (alpha) GlStateManager.enableAlphaTest() else GlStateManager.disableAlphaTest()
            GlStateManager.depthMask(writes); GlStateManager.blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha)
            GlStateManager.color4f(1f, 1f, 1f, 1f)
        }
    }
    *///?}
}
