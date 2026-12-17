package org.polyfrost.polyplus.client.admin.backtrack
//? if = 1.8.9 {
/*import net.minecraft.client.Minecraft
import net.minecraft.client.render.PostChain
import net.minecraft.client.render.pipeline.RenderTarget
import net.minecraft.client.render.platform.GLX
import net.minecraft.client.render.platform.GlStateManager
import net.minecraft.entity.Entity
import net.minecraft.resources.Identifier
import org.lwjgl.opengl.GL11
import org.polyfrost.polyplus.client.admin.aiming.AimVector

/** Private mask/blur buffers; the vanilla spectator outline target remains untouched. */
internal object LegacyModelOutline {
    private var post: PostChain?=null
    private var width=0;private var height=0
    @JvmStatic var color: Int?=null;private set
    fun close() {post?.close();post=null;width=0;height=0;color=null}
    fun render(ghost: BacktrackModels.Ghost,camera: AimVector) {
        if(ghost.outline ushr 24==0||!GLX.usePostProcess||!GLX.useFbo())return
        val mc=Minecraft.getInstance();val main=mc.renderTarget
        var chain=post
        if(chain==null) {
            chain=PostChain(mc.textureManager,mc.resourceManager,main,Identifier.fromNamespaceAndPath("minecraft","shaders/post/entity_outline.json"))
            post=chain
        }
        if(width!=main.viewWidth||height!=main.viewHeight) {width=main.viewWidth;height=main.viewHeight;chain.resize(width,height)}
        val mask: RenderTarget=chain.getTempTarget("final")
        val p=ghost.position-camera
        GL11.glMatrixMode(GL11.GL_PROJECTION);GL11.glPushMatrix()
        GL11.glMatrixMode(GL11.GL_MODELVIEW);GL11.glPushMatrix()
        try {
            mask.setClearColor(0f,0f,0f,0f);mask.clear();mask.bindWrite(false)
            color=ghost.outline
            mc.entityRenderDispatcher.setSolidRender(true)
            try {mc.entityRenderDispatcher.render(ghost.entity,p.x,p.y,p.z,ghost.entity.yaw,0f)}
            finally {mc.entityRenderDispatcher.setSolidRender(false);color=null}
            chain.process(0f);main.bindWrite(false)
            GlStateManager.enableBlend();GlStateManager.blendFuncSeparate(770,771,0,1)
            mask.draw(width,height,false)
        } finally {
            color=null;main.bindWrite(false)
            GL11.glMatrixMode(GL11.GL_PROJECTION);GL11.glPopMatrix()
            GL11.glMatrixMode(GL11.GL_MODELVIEW);GL11.glPopMatrix()
        }
    }
}
*///?}
