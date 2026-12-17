/* Native model capture for ModuleChams / ESP, LiquidBounce 0.43.0 adapter.
 * CCBlueX, GPL-3.0-or-later. Isolated buffers never flush the vanilla entity queue. */
package org.polyfrost.polyplus.client.admin.visual

import net.minecraft.client.Minecraft
import org.joml.Quaternionf
import org.polyfrost.polyplus.client.admin.aiming.AimVector
//? if > 1.8.9 {
import com.mojang.blaze3d.pipeline.RenderTarget
import com.mojang.blaze3d.pipeline.TextureTarget
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.PoseStack
import net.minecraft.world.entity.Entity
import net.minecraft.client.renderer.RenderBuffers
import org.polyfrost.oneconfig.internal.ui.RenderTargetFbo
//? if >= 1.21.10 {
import net.minecraft.client.renderer.entity.EntityRenderer
import net.minecraft.client.renderer.entity.state.EntityRenderState
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState
import net.minecraft.client.renderer.SubmitNodeStorage
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher
//? if >= 26.1 {
import net.minecraft.client.renderer.state.level.CameraRenderState
//?} else {
/*import net.minecraft.client.renderer.state.CameraRenderState
*///?}
//?}
//? if >= 26.3 {
import com.mojang.renderpearl.api.GpuFormat
import org.joml.Vector4f
import java.util.Optional
import java.util.OptionalDouble
//?} elif >= 26.2 {
/*import com.mojang.blaze3d.GpuFormat
*///?}
//?} else {
/*import net.minecraft.entity.Entity
import net.minecraft.client.render.pipeline.RenderTarget
import org.polyfrost.polyplus.client.admin.backtrack.LegacyModelState
import org.lwjgl.opengl.GL11
*///?}

object VisualModels {
    data class Model(val entity: Entity,val position: AimVector,val partial: Float,
        //? if >= 1.21.10
        val state: EntityRenderState,
    )
    @JvmStatic var capturing=false;private set
    //? if = 1.8.9
    //var batchOwnsLegacyState=false
    private var target: RenderTarget?=null
    //? if > 1.8.9 {
    private var buffers: RenderBuffers?=null
    //? if >= 1.21.10 {
    private var features: FeatureRenderDispatcher?=null
    private var storage: SubmitNodeStorage?=null
    //?}
    //?}
    fun capture(entity: Entity,partial: Float): Model {
        val position=VisualTargets.position(entity,partial)
        //? if >= 1.21.10 {
        val mc=Minecraft.getInstance()
        @Suppress("UNCHECKED_CAST")val renderer=mc.entityRenderDispatcher.getRenderer(entity) as EntityRenderer<Entity,EntityRenderState>
        val state=renderer.createRenderState();renderer.extractRenderState(entity,state,partial)
        state.x=position.x;state.y=position.y;state.z=position.z;state.outlineColor=0;state.nameTag=null
        if(state is LivingEntityRenderState){state.isInvisible=false;state.isInvisibleToPlayer=false}
        return Model(entity,position,partial,state)
        //?} else {
        /*return Model(entity,position,partial)
        *///?}
    }
    fun target(w: Int,h: Int): RenderTarget {
        val old=target
        if(old!=null&&old.width==w&&old.height==h)return old
        old?.destroyBuffers()
        //? if >= 26.3 {
        return TextureTarget("badlion_admin_visuals",w,h,GpuFormat.RGBA8_UNORM,GpuFormat.D32_FLOAT).also {target=it}
        //?} elif >= 26.2 {
        /*return TextureTarget("badlion_admin_visuals",w,h,true,GpuFormat.RGBA8_UNORM).also {target=it}
        *///?} elif >= 1.21.10 {
        /*return TextureTarget("badlion_admin_visuals",w,h,true).also {target=it}
        *///?} elif > 1.8.9 {
        /*return TextureTarget(w,h,true,Minecraft.ON_OSX).also {target=it}
        *///?} else {
        /*return RenderTarget(w,h,true).also {target=it}
        *///?}
    }
    fun fbo(target: RenderTarget): Int {
        //? if > 1.8.9
        return RenderTargetFbo.getFboId(target)
        //? if = 1.8.9
        //return target.frameBufferId
    }
    fun texture(target: RenderTarget): Int {
        //? if > 1.8.9
        return RenderTargetFbo.getColorTexId(target)
        //? if = 1.8.9
        //return target.colorTextureId
    }
    fun main(): RenderTarget {
        //? if >= 26.2
        return Minecraft.getInstance().gameRenderer.mainRenderTarget()
        //? if > 1.8.9 && < 26.2
        //return Minecraft.getInstance().mainRenderTarget
        //? if = 1.8.9
        //return Minecraft.getInstance().renderTarget
    }
    fun render(model: Model,camera: AimVector,rotation: Quaternionf,target: RenderTarget) {
        check(!capturing);capturing=true
        val mc=Minecraft.getInstance();val p=model.position-camera
        try {
            //? if > 1.8.9 {
            val pose=PoseStack();pose.mulPose(org.joml.Matrix4f().rotation(Quaternionf(rotation).conjugate()))
            val renderBuffers=buffers?:RenderBuffers(1).also {buffers=it}
            //? if >= 1.21.10 {
            val nodes=SubmitNodeStorage()
            val cameraState=CameraRenderState().apply {pos=net.minecraft.world.phys.Vec3(camera.x,camera.y,camera.z);orientation=rotation}
            //? if >= 26.2 {
            val dispatcher=features?:FeatureRenderDispatcher(renderBuffers,mc.modelManager,mc.atlasManager,mc.font,mc.gameRenderer.gameRenderState()).also {features=it}
            //?} else {
            /*val oldNodes=storage?:SubmitNodeStorage().also {storage=it}
            val dispatcher=features?:FeatureRenderDispatcher(oldNodes,
                //? if >= 26.1 {
                mc.modelManager,
                //?} else {
                /^mc.blockRenderer,
                ^///?}
                renderBuffers.bufferSource(),mc.atlasManager,renderBuffers.outlineBufferSource(),renderBuffers.crumblingBufferSource(),mc.font
                //? if >= 26.1
                ,mc.gameRenderer.gameRenderState
            ).also {features=it}
            *///?}
            //? if >= 26.3 {
            mc.entityRenderDispatcher.submit(model.state,cameraState,p.x,p.y,p.z,pose,nodes)
            dispatcher.prepareFrame(nodes).use {frame->
                RenderSystem.getDevice().createCommandEncoder().createRenderPass({"badlion_admin_model"},target.colorTextureView!!,Optional.empty(),target.depthTextureView,OptionalDouble.empty()).use {pass->
                    RenderSystem.bindDefaultUniforms(pass);FeatureRenderDispatcher.renderAllFeatures(pass,frame)
                }
            }
            renderBuffers.endFrame()
            //?} else {
            /*val oldColor=RenderSystem.outputColorTextureOverride;val oldDepth=RenderSystem.outputDepthTextureOverride
            RenderSystem.outputColorTextureOverride=target.colorTextureView;RenderSystem.outputDepthTextureOverride=target.depthTextureView
            try {
                //? if >= 26.2 {
                mc.entityRenderDispatcher.submit(model.state,cameraState,p.x,p.y,p.z,pose,nodes)
                dispatcher.renderAllFeatures(nodes);renderBuffers.endFrame()
                //?} else {
                /^mc.entityRenderDispatcher.submit(model.state,cameraState,p.x,p.y,p.z,pose,oldNodes)
                dispatcher.renderAllFeatures();dispatcher.endFrame();renderBuffers.bufferSource().endBatch()
                ^///?}
            }finally{RenderSystem.outputColorTextureOverride=oldColor;RenderSystem.outputDepthTextureOverride=oldDepth}
            *///?}
            //?} else {
            /*target.bindWrite(false);pose.translate(p.x,p.y,p.z)
            val renderer=mc.entityRenderDispatcher.getRenderer(model.entity)
            renderer.render(model.entity,model.entity.yRot,model.partial,pose,renderBuffers.bufferSource(),0xF000F0)
            renderBuffers.bufferSource().endBatch()
            *///?}
            //?} else {
            /*val saved=if(batchOwnsLegacyState)null else LegacyModelState();val shadows=mc.entityRenderDispatcher.shouldRenderShadow()
            GL11.glPushMatrix()
            try {
                target.bindWrite(false);mc.entityRenderDispatcher.setRenderShadow(false)
                mc.entityRenderDispatcher.getRenderer<Entity>(model.entity).render(model.entity,p.x,p.y,p.z,model.entity.yaw,model.partial)
            }finally{mc.entityRenderDispatcher.setRenderShadow(shadows);GL11.glPopMatrix();saved?.restore()}
            *///?}
        }finally{capturing=false}
    }
    fun close() {
        if(capturing)return
        target?.destroyBuffers();target=null
        //? if >= 1.21.10
        features?.close();features=null;storage=null
        //? if > 1.8.9
        buffers=null
    }
}
