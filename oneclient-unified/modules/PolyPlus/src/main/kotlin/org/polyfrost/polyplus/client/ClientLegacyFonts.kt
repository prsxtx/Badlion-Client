package org.polyfrost.polyplus.client

//? if = 1.8.9 {
/*import net.minecraft.client.Minecraft
import net.minecraft.client.render.platform.GlStateManager
import net.minecraft.resources.Identifier
import org.badlion.client.fonts.ClientFonts
import org.badlion.client.fonts.FontAtlas
import org.lwjgl.opengl.GL11

/** Draws through the existing game glyph path, preserving chat formatting and shadow colors. */
object ClientLegacyFonts {
    @JvmStatic fun width(chr: Char): Int {
        if (ClientFonts.vanilla() || chr.code !in 32..255 || chr.code == 167) return -1
        return FontAtlas.get(ClientFonts.current().id()).gameAdvance(chr.code)
    }

    @JvmStatic fun draw(chr: Char, x: Float, y: Float, italic: Boolean): Float {
        val atlas = FontAtlas.get(ClientFonts.current().id())
        val index = chr.code - 32
        val u = index % 16 / 16f; val v = index / 16 / 16f
        val side = atlas.cell * atlas.gameSize / atlas.em
        val top = y + 7f - atlas.baseline * atlas.gameSize / atlas.em
        val skew = if (italic) 1f else 0f
        val previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D)
        Minecraft.getInstance().textureManager.bind(Identifier.fromNamespaceAndPath("badlion_client", "textures/font/${atlas.id}.png"))
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR)
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR)
        GL11.glBegin(GL11.GL_TRIANGLE_STRIP)
        GL11.glTexCoord2f(u,v); GL11.glVertex3f(x+skew,top,0f)
        GL11.glTexCoord2f(u,v+1/16f); GL11.glVertex3f(x-skew,top+side,0f)
        GL11.glTexCoord2f(u+1/16f,v); GL11.glVertex3f(x+side+skew,top,0f)
        GL11.glTexCoord2f(u+1/16f,v+1/16f); GL11.glVertex3f(x+side-skew,top+side,0f)
        GL11.glEnd()
        GlStateManager.bindTexture(previous)
        return width(chr).toFloat()
    }
}
*///?}
