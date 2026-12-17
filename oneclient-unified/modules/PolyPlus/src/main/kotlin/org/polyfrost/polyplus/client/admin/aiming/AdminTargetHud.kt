package org.polyfrost.polyplus.client.admin.aiming

import net.minecraft.client.Minecraft
import org.polyfrost.polyplus.client.admin.AimbotOptions
import kotlin.math.ceil
import kotlin.math.floor
//? if > 1.8.9 {
//? if >= 26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor as Graphics
//?} else {
/*import net.minecraft.client.gui.GuiGraphics as Graphics
*///?}
//?} else {
/*import net.minecraft.client.render.Window
import net.minecraft.client.gui.GuiElement
import org.lwjgl.opengl.GL11
*///?}

object AdminTargetHud {
    //? if > 1.8.9 {
    @JvmStatic fun render(graphics: Graphics) {
        val mc=Minecraft.getInstance()
        //? if >= 26.2 {
        if(mc.gui.hud.isHidden)return
        //?} else {
        /*if(mc.options.hideGui)return
        *///?}
        val width=mc.window.guiScaledWidth;val screenHeight=mc.window.guiScaledHeight
    //?} else {
    /*@JvmStatic fun render() {
        val mc=Minecraft.getInstance();if(mc.options.hideGui)return
        val window=Window(mc);val width=window.width;val screenHeight=window.height
    *///?}
        val target=AdminTargetRenderer.target()?:return
        val o=AimbotOptions.snapshot().targetRendering
        if(!o.enabled||o.mode !in listOf("Text2D","Arrow"))return
        val h=if(o.mode=="Arrow")target.height else o.text.height.value(target.height,target.health,target.maxHealth,target.age,AdminTargetRenderer.partial())
        val (x,y)=AdminTargetRenderer.screen(h,width,screenHeight)?:return
        if(o.mode=="Text2D") {
            val style=o.text;val scale=style.scale;val color=TargetRenderingOptions.argb(style.color)
            //? if >= 1.21.10 {
            graphics.pose().pushMatrix();graphics.pose().scale(scale,scale)
            //?} elif > 1.8.9 {
            /*graphics.pose().pushPose();graphics.pose().scale(scale,scale,1f)
            *///?} else {
            /*GL11.glPushMatrix();GL11.glScalef(scale,scale,1f)
            *///?}
            try {for((i,line)in style.lines.withIndex()) {
                //? if > 1.8.9 {
                val tx=(x/scale-mc.font.width(line)/2f).toInt();val ty=(y/scale-4.5f+i*9).toInt()
                //? if >= 26.1 {
                graphics.text(mc.font,line,tx,ty,color,style.shadow)
                //?} else {
                /*graphics.drawString(mc.font,line,tx,ty,color,style.shadow)
                *///?}
                //?} else {
                /*val tx=x/scale-mc.textRenderer.getWidth(line)/2f;val ty=y/scale-4.5f+i*9
                if(style.shadow)mc.textRenderer.drawWithShadow(line,tx,ty,color) else mc.textRenderer.draw(line,tx.toInt(),ty.toInt(),color)
                *///?}
            }}finally {
                //? if >= 1.21.10 {
                graphics.pose().popMatrix()
                //?} elif > 1.8.9 {
                /*graphics.pose().popPose()
                *///?} else {
                /*GL11.glPopMatrix()
                *///?}
            }
        } else {
            val color=TargetRenderingOptions.argb(o.arrow.color);val outline=TargetRenderingOptions.argb(o.arrow.outlineColor)
            val top=y-10*o.arrow.size;val half=5*o.arrow.size
            fun fill(x1: Int,y1: Int,x2: Int,y2: Int,c: Int) {
                //? if > 1.8.9
                graphics.fill(x1,y1,x2,y2,c)
                //? if = 1.8.9
                //GuiElement.fill(x1,y1,x2,y2,c)
            }
            val minY=maxOf(0,floor(top).toInt());val maxY=minOf(screenHeight,ceil(y).toInt())
            for(row in minY until maxY) {
                val spread=half*(1-((row+.5f-top)/(y-top)).coerceIn(0f,1f))
                val left=maxOf(0,floor(x-spread).toInt());val right=minOf(width,ceil(x+spread).toInt())
                if(right<=left)continue
                fill(left,row,right,row+1,color)
                if(outline ushr 24!=0) {fill(left,row,left+1,row+1,outline);fill(right-1,row,right,row+1,outline);if(row==minY)fill(left,row,right,row+1,outline)}
            }
        }
    }
}
