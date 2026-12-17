package org.polyfrost.polyplus.client.titans

import org.badlion.titans.Rank
import net.minecraft.resources.Identifier
import org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig as Options
import java.util.UUID

//? if > 1.8.9 {
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.Style
//? if >= 1.21.10 {
import net.minecraft.network.chat.FontDescription
//?}
//?} else {
/*import net.minecraft.client.entity.living.player.ClientPlayerEntity
import org.polyfrost.polyplus.client.emoji.EmojiFont
*///?}

/** Uses the existing nametag/TAB hooks and the original rank artwork. Authority stays in TitansService. */
object TitansRankBadges {
    private val textures = Rank.values().associateWith { Identifier.fromNamespaceAndPath("adin", "textures/ranks/${it.id()}_nametag.png") }
    @JvmStatic fun tabAdvance(uuid: UUID): Int = if (TitansService.rank(uuid) == null) 0 else
        Options.titansTabSize.coerceIn(4, 16) + Options.titansTabGap.coerceIn(0, 12)
    @JvmStatic fun tabNameOffset(uuid: UUID): Int = if (Options.titansTabSide == 1) 0 else tabAdvance(uuid)
    @JvmStatic fun tabRowHeight(): Int = if (Options.titansEnabled && Options.titansTabRanks) maxOf(9, Options.titansTabSize.coerceIn(4, 16) + 1) else 9
    @JvmStatic fun tabYOffset(): Int = (tabRowHeight() - 9) / 2

    // TAB icons are images, independent of the selected text font and glyph batching.
    //? if >= 26.1 {
    @JvmStatic fun drawTab(graphics: net.minecraft.client.gui.GuiGraphicsExtractor, uuid: UUID, x: Int, y: Int, nameWidth: Int) {
    //?} elif > 1.8.9 {
    /*@JvmStatic fun drawTab(graphics: net.minecraft.client.gui.GuiGraphics, uuid: UUID, x: Int, y: Int, nameWidth: Int) {
    *///?} else {
    /*@JvmStatic fun drawTab(uuid: UUID, x: Int, y: Int, nameWidth: Int) {
    *///?}
        val rank = TitansService.rank(uuid) ?: return
        val size = Options.titansTabSize.coerceIn(4, 16)
        val bx = x + if (Options.titansTabSide == 1) nameWidth + Options.titansTabGap.coerceIn(0, 12) else 0
        val by = y + (8 - size) / 2
        //? if >= 1.21.8 {
        graphics.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, textures.getValue(rank), bx, by,
            0f, 0f, size, size, 50, 50, 50, 50)
        //?} elif > 1.8.9 {
        /*graphics.blit(textures.getValue(rank), bx, by, size, size, 0f, 0f, 50, 50, 50, 50)
        *///?} else {
        /*val item = Pending(rank, size, bx.toFloat(), y.toFloat(), 1f)
        if (inTab) { if (pending.size < 256) pending.add(item) } else draw(item)
        *///?}
    }

    //? if > 1.8.9 {
    private val fonts = (4..16).associateWith { size ->
        val id = Identifier.fromNamespaceAndPath("adin", "ranks/size_$size")
        //? if >= 1.21.10 {
        Style.EMPTY.withFont(FontDescription.Resource(id)).withColor(0xFFFFFF).withBold(false).withItalic(false)
        //?} else {
        /*Style.EMPTY.withFont(id).withColor(0xFFFFFF).withBold(false).withItalic(false)
        *///?}
    }
    private val spacing = Identifier.fromNamespaceAndPath("adin", "ranks/spacing").let { id ->
        //? if >= 1.21.10 {
        Style.EMPTY.withFont(FontDescription.Resource(id)).withBold(false).withItalic(false)
        //?} else {
        /*Style.EMPTY.withFont(id).withBold(false).withItalic(false)
        *///?}
    }

    @JvmStatic fun decorate(name: Component, uuid: UUID, tab: Boolean): Component {
        if (!(if (tab) Options.titansTabRanks else Options.titansNametagRanks)) return name
        val rank = TitansService.rank(uuid) ?: return name
        val size = (if (tab) Options.titansTabSize else Options.titansNametagSize).coerceIn(4, 16)
        val gap = (if (tab) Options.titansTabGap else Options.titansNametagGap).coerceIn(0, 12)
        val right = (if (tab) Options.titansTabSide else Options.titansNametagSide) == 1
        val icon = Component.literal(rank.glyph()).setStyle(fonts.getValue(size))
        val space = Component.literal((0xE200 + gap).toChar().toString()).setStyle(spacing)
        return if (right) Component.empty().append(name).append(space).append(icon)
            else Component.empty().append(icon).append(space).append(name)
    }
    //?} else {
    /*private data class Pending(val rank: Rank, val size: Int, val x: Float, val y: Float, val alpha: Float)
    private val legacyRanks = Rank.values()
    private val pending = ArrayList<Pending>(80)
    private var inTab = false

    @JvmStatic fun decorateLegacy(name: String, uuid: UUID, tab: Boolean): String {
        if (!(if (tab) Options.titansTabRanks else Options.titansNametagRanks)) return name
        val rank = TitansService.rank(uuid) ?: return name
        val size = (if (tab) Options.titansTabSize else Options.titansNametagSize).coerceIn(4, 16)
        val gap = (if (tab) Options.titansTabGap else Options.titansNametagGap).coerceIn(0, 12)
        val icon = (0xE100 + (size - 4) * legacyRanks.size + rank.ordinal).toChar().toString()
        val space = (0xE200 + gap).toChar().toString()
        return if ((if (tab) Options.titansTabSide else Options.titansNametagSide) == 1) name + "§r" + space + icon else icon + space + name
    }

    @JvmStatic fun decorateLegacyNameTag(entity: Any?, original: String, decorated: String): String =
        if (entity is ClientPlayerEntity && original == entity.displayName.formattedString) decorateLegacy(decorated, entity.uuid, false) else decorated

    @JvmStatic fun legacyWidth(chr: Char): Int = when (chr.code) {
        in 0xE100 until (0xE100 + 13 * legacyRanks.size) -> 4 + (chr.code - 0xE100) / legacyRanks.size
        in 0xE200..0xE20C -> chr.code - 0xE200
        else -> -1
    }

    @JvmStatic fun drawLegacy(chr: Char, x: Float, y: Float, alpha: Float) {
        val index = chr.code - 0xE100
        if (index !in 0 until 13 * legacyRanks.size) return
        val item = Pending(legacyRanks[index % legacyRanks.size], 4 + index / legacyRanks.size, x, y, alpha)
        if (inTab) { if (pending.size < 256) pending.add(item) } else draw(item)
    }

    private fun draw(item: Pending) {
        val texture = Identifier.fromNamespaceAndPath("adin", "textures/ranks/${item.rank.id()}_nametag.png")
        val y = item.y + (8 - item.size) / 2f
        EmojiFont.drawLegacyQuad(texture, item.x, y, item.x + item.size, y + item.size, 0f, 0f, 1f, 1f, item.alpha)
    }

    @JvmStatic fun beginTab() { pending.clear(); inTab = true }
    @JvmStatic fun flushTab() {
        inTab = false
        try { pending.forEach(::draw) } finally { pending.clear() }
    }
    *///?}
}
