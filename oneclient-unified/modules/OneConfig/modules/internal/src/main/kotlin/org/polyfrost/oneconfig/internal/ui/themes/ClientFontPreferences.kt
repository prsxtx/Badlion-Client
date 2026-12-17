package org.polyfrost.oneconfig.internal.ui.themes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import org.badlion.client.fonts.ClientFonts
import org.polyfrost.compose.render.FontManager
import org.polyfrost.oneconfig.api.hud.v1.HudManager

var clientFontRevision by mutableIntStateOf(0)
    private set

fun selectClientFont(value: Int) {
    ClientFonts.select(value)
    FontManager.invalidateMetrics()
    HudManager.invalidate()
    clientFontRevision++
}

fun clientFontFamily(): FontFamily {
    if (ClientFonts.vanilla()) return FontFamily(
        Font("assets/oneconfig/fonts/minecraft/Minecraft-Regular.otf"),
        Font("assets/oneconfig/fonts/minecraft/Minecraft-Bold.otf", FontWeight.Bold)
    )
    val selected = ClientFonts.current()
    if (selected.regular() == null) return FontFamily.Default
    return FontFamily(Font(selected.regular()), Font(selected.bold(), FontWeight.Bold), Font(selected.italic(), style = FontStyle.Italic))
}
