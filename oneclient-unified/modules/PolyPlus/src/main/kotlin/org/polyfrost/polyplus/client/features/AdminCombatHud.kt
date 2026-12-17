package org.polyfrost.polyplus.client.features

import net.minecraft.client.Minecraft
import org.badlion.client.AdminFeatures
import org.polyfrost.polyplus.client.utils.ClientPlatform
//? if >1.8.9 {
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor as CombatGraphics
//?} else {
/*import net.minecraft.client.gui.GuiGraphics as CombatGraphics
*///?}
//?} else {
/*import net.minecraft.client.render.Window
*///?}

object AdminCombatHud {
    //? if >1.8.9 {
    @JvmStatic fun renderHud(graphics: CombatGraphics) {
        val mc = Minecraft.getInstance()
        if (mc.player == null || ClientPlatform.currentScreen() != null || !AdminFeatures.enabled()) return
        //? if >=26.2 {
        if (mc.gui.hud.isHidden) return
        //?} else {
        /*if (mc.options.hideGui) return
        *///?}
        var y = 8
        for (line in LocalCombat.hudLines) {
            //? if >=26.1 {
            graphics.text(mc.font, line, 8, y, -1)
            //?} else {
            /*graphics.drawString(mc.font, line, 8, y, -1)
            *///?}
            y += 11
        }
        LocalCombat.distanceLabel?.let { line ->
            val x = (mc.window.guiScaledWidth - mc.font.width(line)) / 2
            val dy = mc.window.guiScaledHeight / 2 + 34
            //? if >=26.1 {
            graphics.text(mc.font, line, x, dy, -1)
            //?} else {
            /*graphics.drawString(mc.font, line, x, dy, -1)
            *///?}
        }
    }
    //?} else {
    /*@JvmStatic fun renderHud() {
        val mc = Minecraft.getInstance()
        if (mc.player == null || mc.options.hideGui || ClientPlatform.currentScreen() != null || !AdminFeatures.enabled()) return
        var y = 8f
        for (line in LocalCombat.hudLines) {
            mc.textRenderer.drawWithShadow(line, 8f, y, -1)
            y += 11f
        }
        LocalCombat.distanceLabel?.let { line ->
            val window = Window(mc)
            mc.textRenderer.drawWithShadow(line, (window.width - mc.textRenderer.getWidth(line)) / 2f, window.height / 2f + 34, -1)
        }
    }
    *///?}
}
