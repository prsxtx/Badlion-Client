package org.polyfrost.polyplus.client.admin.backtrack
//? if = 1.8.9 {
/*import net.minecraft.client.render.platform.GLX
import net.minecraft.client.render.platform.GlStateManager as G
import org.lwjgl.BufferUtils
import org.lwjgl.opengl.GL11 as L
import org.lwjgl.opengl.GL14
import org.lwjgl.opengl.GL13
import org.lwjgl.opengl.GL12

/** Restore through Minecraft's state cache, rather than leaving it stale after glPopAttrib. */
internal class LegacyModelState {
    private val flags=listOf(L.GL_ALPHA_TEST,L.GL_BLEND,L.GL_DEPTH_TEST,L.GL_CULL_FACE,L.GL_LIGHTING,
        L.GL_FOG,L.GL_COLOR_MATERIAL,L.GL_NORMALIZE,GL12.GL_RESCALE_NORMAL).associateWith(L::glIsEnabled)
    private val depth=L.glGetBoolean(L.GL_DEPTH_WRITEMASK)
    private val depthFunc=L.glGetInteger(L.GL_DEPTH_FUNC)
    private val alphaFunc=L.glGetInteger(L.GL_ALPHA_TEST_FUNC);private val alphaRef=L.glGetFloat(L.GL_ALPHA_TEST_REF)
    private fun floats(key: Int)=BufferUtils.createFloatBuffer(4).also {L.glGetFloat(key,it)}
    private val color=floats(L.GL_CURRENT_COLOR);private val clear=floats(L.GL_COLOR_CLEAR_VALUE)
    private val blend=intArrayOf(GL14.GL_BLEND_SRC_RGB,GL14.GL_BLEND_DST_RGB,GL14.GL_BLEND_SRC_ALPHA,GL14.GL_BLEND_DST_ALPHA).map(L::glGetInteger)
    private val viewport=BufferUtils.createIntBuffer(16).also {L.glGetInteger(L.GL_VIEWPORT,it)}
    private val active=L.glGetInteger(GL13.GL_ACTIVE_TEXTURE)
    private val textures=(0..2).map {index->
        G.activeTexture(GLX.GL_TEXTURE0+index)
        Triple(L.glIsEnabled(L.GL_TEXTURE_2D),L.glGetInteger(L.GL_TEXTURE_BINDING_2D),floats(L.GL_CURRENT_TEXTURE_COORDS))
    }.also {G.activeTexture(active)}
    fun restore() {
        fun set(flag: Int,on: ()->Unit,off: ()->Unit) {
            // Raw effect passes do not update Minecraft's cache. Force both the
            // cached value and real driver state back, including alpha testing.
            if(flags[flag]==true){off();on()}else{on();off()}
        }
        set(L.GL_ALPHA_TEST,G::enableAlphaTest,G::disableAlphaTest);G.alphaFunc(alphaFunc,alphaRef)
        set(L.GL_BLEND,G::enableBlend,G::disableBlend);G.blendFuncSeparate(blend[0],blend[1],blend[2],blend[3])
        set(L.GL_DEPTH_TEST,G::enableDepthTest,G::disableDepthTest);G.depthMask(depth);G.depthFunc(depthFunc)
        set(L.GL_CULL_FACE,G::enableCull,G::disableCull);set(L.GL_LIGHTING,G::enableLighting,G::disableLighting)
        set(L.GL_FOG,G::enableFog,G::disableFog);set(L.GL_COLOR_MATERIAL,G::enableColorMaterial,G::disableColorMaterial)
        set(L.GL_NORMALIZE,G::enableNormalize,G::disableNormalize);set(GL12.GL_RESCALE_NORMAL,G::enableRescaleNormal,G::disableRescaleNormal)
        for((index,t)in textures.withIndex()) {
            val unit=GLX.GL_TEXTURE0+index;G.activeTexture(unit)
            if(t.first)G.enableTexture() else G.disableTexture();G.bindTexture(t.second)
            GLX.multiTexCoord2f(unit,t.third[0],t.third[1])
        }
        G.activeTexture(active);G.color4f(color[0],color[1],color[2],color[3]);G.clearColor(clear[0],clear[1],clear[2],clear[3])
        G.colorMask(true,true,true,true);G.viewport(viewport[0],viewport[1],viewport[2],viewport[3])
    }
}
*///?}
