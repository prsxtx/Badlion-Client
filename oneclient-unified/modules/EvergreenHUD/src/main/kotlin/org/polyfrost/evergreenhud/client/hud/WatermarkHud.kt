package org.polyfrost.evergreenhud.client.hud

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import org.polyfrost.compose.composables.*
import org.polyfrost.compose.layout.PolyAlign
import org.polyfrost.compose.render.FilterQuality
import org.polyfrost.compose.render.PolyBitmap
import org.polyfrost.compose.render.PolyColor
import org.polyfrost.evergreenhud.client.utils.applyCase
import org.polyfrost.oneconfig.api.config.v1.annotations.Switch
import org.polyfrost.oneconfig.api.hud.v1.Hud
import org.polyfrost.oneconfig.api.hud.v1.Font
import org.polyfrost.oneconfig.utils.v1.dsl.mc

/** Uses the same skin/head cache as Player Head; no duplicate skin downloads. */
class WatermarkHud : Hud("watermark.json", "Watermark", Category.INFO) {
    @Switch(title = "Show Logo") var showLogo = true
    @Switch(title = "Show Client Name") var showClientName = true
    @Switch(title = "Show Player Name") var showPlayerName = true
    @Switch(title = "Show Skin Head") var showHead = true

    private var playerName = mutableStateOf("Player")
    private var head = mutableStateOf<PolyBitmap?>(null)

    override fun defaultPosition(): Pair<Float, Float> = 0f to 0f
    override fun canMergeBackground(): Boolean = true

    override fun update(): Boolean {
        //? if > 1.8.9
        val name = mc.user.name
        //? if = 1.8.9
        //val name = mc.session.username
        val nextHead = if (showHead) PlayerHeadTexture.current() else null
        val changed = playerName.value != name || head.value !== nextHead
        playerName.value = name
        head.value = nextHead
        return changed
    }

    @Composable
    override fun Content() {
        val scale = textScale.coerceAtLeast(0.01f)
        val side = 16f * scale
        val label = applyCase(buildList {
            if (showClientName) add("Badlion Client")
            if (showPlayerName) add(if (isReal) playerName.value else "Player")
        }.joinToString(" | "))
        PolyBox(hudBackground().padding(padLeft + 3f * scale, padTop + 3f * scale,
            padRight + 3f * scale, padBottom + 3f * scale)) {
            PolyRow(gap = 4f * scale) {
                if (showLogo) Picture(WatermarkArt.logo, side, FilterQuality.Low)
                if (label.isNotEmpty()) {
                    val color = PolyColor(textColor, textChroma, textChromaSpeed)
                    val modifier = PolyModifier.align(PolyAlign.Center)
                    if (font == Font.Minecraft) PolyMcText(label, color = color, shadow = showShadow,
                        scale = scale, modifier = modifier)
                    else PolyText(label, color = color, fontSize = 12f * scale, shadow = showShadow,
                        shadowColor = PolyColor(shadowColor, shadowChroma, shadowChromaSpeed),
                        shadowOffset = shadowOffsetX, font = getPoppinsFontName(), modifier = modifier)
                }
                if (showHead) Picture(head.value ?: PlayerHeadTexture.current(), side, FilterQuality.None)
            }
        }
    }

    @Composable
    private fun Picture(bitmap: PolyBitmap?, side: Float, quality: FilterQuality) {
        PolyCanvas(PolyModifier.size(side, side).align(PolyAlign.Center)) { x, y, w, h ->
            bitmap?.let { image(it, x, y, w, h, quality) }
        }
    }

    override fun clone(): Hud = (super.clone() as WatermarkHud).also {
        it.playerName = mutableStateOf("Player")
        it.head = mutableStateOf(null)
    }
}

private object WatermarkArt {
    val logo: PolyBitmap? by lazy {
        WatermarkArt::class.java.getResourceAsStream("/assets/evergreenhud/branding/badlion.png")
            ?.use { PolyBitmap.decode(it.readBytes()) }
    }
}
