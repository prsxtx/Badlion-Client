package org.polyfrost.polyplus.client.admin.backtrack
//? if > 1.8.9 && < 1.21.10 {
/*import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.PostChain
import net.minecraft.client.renderer.OutlineBufferSource
import net.minecraft.client.renderer.MultiBufferSource
import com.mojang.blaze3d.pipeline.RenderTarget
import com.mojang.blaze3d.vertex.ByteBufferBuilder
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.VertexConsumer
import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.resources.Identifier

/** Isolated outline buffers prevent re-flushing or recoloring vanilla's outlined entities. */
internal object ModernModelOutline {
    private var post: PostChain?=null
    private var width=0;private var height=0
    private val storage by lazy {ByteBufferBuilder(256)}
    private val outlines by lazy {OutlineBufferSource(MultiBufferSource.immediate(storage))}
    @JvmStatic var target: RenderTarget?=null;private set
    fun close() {post?.close();post=null;width=0;height=0;target=null}
    private val discard=object: VertexConsumer {
        override fun addVertex(x: Float,y: Float,z: Float)=this
        override fun setColor(r: Int,g: Int,b: Int,a: Int)=this
        override fun setUv(u: Float,v: Float)=this
        override fun setUv1(u: Int,v: Int)=this
        override fun setUv2(u: Int,v: Int)=this
        override fun setNormal(x: Float,y: Float,z: Float)=this
    }
    fun render(ghost: BacktrackModels.Ghost,pose: PoseStack) {
        if(ghost.outline ushr 24==0)return
        val mc=Minecraft.getInstance();val main=mc.mainRenderTarget
        var chain=post
        if(chain==null) {
            chain=PostChain(mc.textureManager,mc.resourceManager,main,Identifier.fromNamespaceAndPath("minecraft","shaders/post/entity_outline.json"))
            post=chain
        }
        if(width!=main.viewWidth||height!=main.viewHeight) {width=main.viewWidth;height=main.viewHeight;chain.resize(width,height)}
        val mask=chain.getTempTarget("final");val oldProjection=org.joml.Matrix4f(RenderSystem.getProjectionMatrix());val oldSort=RenderSystem.getVertexSorting()
        val c=ghost.outline
        try {
            mask.setClearColor(0f,0f,0f,0f);mask.clear(Minecraft.ON_OSX);mask.bindWrite(false);target=mask
            outlines.setColor(c ushr 16 and 255,c ushr 8 and 255,c and 255,c ushr 24)
            val buffers=MultiBufferSource {type->type.outline().map {outlines.getBuffer(it)}.orElse(discard)}
            mc.entityRenderDispatcher.getRenderer(ghost.entity).render(ghost.entity,ghost.entity.yRot,0f,pose,buffers,ghost.light)
            outlines.endOutlineBatch();target=null
            chain.process(0f);main.bindWrite(false)
            RenderSystem.enableBlend();RenderSystem.blendFuncSeparate(770,771,0,1)
            mask.blitToScreen(width,height,false)
        } finally {
            target=null;main.bindWrite(false);RenderSystem.setProjectionMatrix(oldProjection,oldSort)
            RenderSystem.enableDepthTest();RenderSystem.depthMask(true);RenderSystem.disableBlend()
        }
    }
}
*///?}
