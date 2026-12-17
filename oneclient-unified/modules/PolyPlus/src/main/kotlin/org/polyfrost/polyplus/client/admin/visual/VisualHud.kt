package org.polyfrost.polyplus.client.admin.visual

import net.minecraft.client.Minecraft
import kotlin.math.floor
import kotlin.math.ceil
//? if >= 26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor as Graphics
//?} elif > 1.8.9 {
/*import net.minecraft.client.gui.GuiGraphics as Graphics
*///?} else {
/*import net.minecraft.client.render.Window
import net.minecraft.client.gui.GuiElement
*///?}

object VisualHud {
    //? if > 1.8.9 {
    @JvmStatic fun render(graphics: Graphics) {
        val rectangles=NativeVisualRenderer.screen();if(rectangles.isEmpty())return
        val mc=Minecraft.getInstance()
        //? if >= 26.2
        if(mc.gui.hud.isHidden)return
        //? if < 26.2
        //if(mc.options.hideGui)return
        val width=mc.window.guiScaledWidth;val height=mc.window.guiScaledHeight
        val scale=mc.window.width.toFloat()/width
    //?} else {
    /*@JvmStatic fun render() {
        val rectangles=NativeVisualRenderer.screen();if(rectangles.isEmpty())return
        val mc=Minecraft.getInstance();if(mc.options.hideGui)return
        val window=Window(mc);val width=window.width;val height=window.height
        val scale=mc.width.toFloat()/width
    *///?}
        for(rect in rectangles) {
            val x1=floor(rect.x1).toInt().coerceIn(0,width);val y1=floor(rect.y1).toInt().coerceIn(0,height)
            val x2=ceil(rect.x2).toInt().coerceIn(0,width);val y2=ceil(rect.y2).toInt().coerceIn(0,height)
            if(x2<=x1||y2<=y1)continue
            //? if > 1.8.9
            graphics.fill(x1,y1,x2,y2,rect.color)
            //? if = 1.8.9
            //GuiElement.fill(x1,y1,x2,y2,rect.color)
        }
    }
}
