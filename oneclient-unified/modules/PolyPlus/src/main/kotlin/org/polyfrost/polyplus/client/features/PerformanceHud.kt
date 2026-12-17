package org.polyfrost.polyplus.client.features

import net.minecraft.client.Minecraft
import org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig as Options
import org.polyfrost.polyplus.client.utils.ClientPlatform
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor as Graphics
//?} elif >1.8.9 {
/*import net.minecraft.client.gui.GuiGraphics as Graphics
*///?} else {
/*import net.minecraft.client.render.Window
*///?}

object PerformanceHud {
    private var performance = emptyList<String>()
    private var waypoints = emptyList<String>()
    private var combined = emptyList<String>()
    private fun lines(third: Boolean): List<String> {
        val p = if (Options.performanceHud) ClientPerformance.hudLines(third) else emptyList()
        val w = if (Options.waypointsHud) Waypoints.lines() else emptyList()
        if (p !== performance || w !== waypoints) {
            performance = p; waypoints = w
            combined = if (p.isEmpty()) w else if (w.isEmpty()) p else p + w
        }
        return combined
    }
    //? if >1.8.9 {
    @JvmStatic fun render(graphics: Graphics) {
        val mc = Minecraft.getInstance()
        if ((!Options.performanceHud && !Options.waypointsHud) || mc.player == null || ClientPlatform.currentScreen() != null) return
        //? if >=26.2 {
        if (mc.gui.hud.isHidden) return
        //?} else {
        /*if (mc.options.hideGui) return
        *///?}
        var y = 8
        for (line in lines(!mc.options.cameraType.isFirstPerson)) {
            val x = maxOf(4, mc.window.guiScaledWidth - mc.font.width(line) - 8)
            //? if >=26.1 {
            graphics.text(mc.font, line, x, y, -1)
            //?} else {
            /*graphics.drawString(mc.font, line, x, y, -1)
            *///?}
            y += 11
        }
    }
    //?} else {
    /*@JvmStatic fun render() {
        val mc = Minecraft.getInstance()
        if ((!Options.performanceHud && !Options.waypointsHud) || mc.player == null || mc.options.hideGui || ClientPlatform.currentScreen() != null) return
        val width = Window(mc).width
        var y = 8f
        for (line in lines(mc.options.perspective != 0)) {
            mc.textRenderer.drawWithShadow(line, maxOf(4, width - mc.textRenderer.getWidth(line) - 8).toFloat(), y, -1)
            y += 11f
        }
    }
    *///?}
}
