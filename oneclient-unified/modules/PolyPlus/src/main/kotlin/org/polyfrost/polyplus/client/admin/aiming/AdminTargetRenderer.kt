/* Native rendering adapter for the LiquidBounce 0.43.0 TargetRenderer port. GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin.aiming

import net.minecraft.client.Minecraft
import net.minecraft.resources.Identifier
import org.joml.Matrix4f
import org.joml.Quaternionf
import org.joml.Vector4f
import org.polyfrost.polyplus.client.admin.visual.NativeVisualRenderer
import org.polyfrost.polyplus.client.admin.AdminAimbot
import org.polyfrost.polyplus.client.admin.AdminBacktrack
import org.polyfrost.polyplus.client.admin.AdminTickBase
import org.polyfrost.polyplus.client.admin.scaffold.ScaffoldVisuals
import org.polyfrost.polyplus.client.admin.AdminScaffold
import org.polyfrost.polyplus.client.admin.AdminTpAura
import org.polyfrost.polyplus.client.admin.tpaura.NativeRouteVisuals
import org.polyfrost.polyplus.client.admin.tickbase.TickBaseVisuals
import org.polyfrost.polyplus.client.admin.AimbotOptions
import org.polyfrost.polyplus.client.admin.backtrack.BacktrackVisuals
import org.polyfrost.polyplus.client.admin.backtrack.BacktrackModels
import org.polyfrost.polyplus.client.admin.inventory.AutoToolPlatform
import org.polyfrost.polyplus.client.render.PoseStack
//? if > 1.8.9 {
import net.minecraft.world.entity.LivingEntity
//? if >= 26.1 {
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents
//? if >= 26.2
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents
//?} elif >= 1.21.10 {
/*import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents
*///?} else {
/*import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents
*///?}
//? if >= 1.21.11 {
import net.minecraft.client.renderer.rendertype.RenderTypes
//?} else {
/*import net.minecraft.client.renderer.RenderType
*///?}
//?} else {
/*import net.minecraft.entity.living.LivingEntity
import org.lwjgl.opengl.GL11
import org.lwjgl.BufferUtils
import org.polyfrost.polyplus.client.render.VertexConsumer
*///?}

object AdminTargetRenderer {
    private data class Frame(val groups: List<Pair<Identifier,AdminMarkerMesh>> = emptyList(),
        val transparent: List<Pair<Identifier,AdminMarkerMesh>> = emptyList(),val target: MarkerTarget?=null,
        val camera: AimVector=AimVector.ZERO,val projection: Matrix4f=Matrix4f(),val partial: Float=0f,val world: Any?=null,
        val model: BacktrackModels.Ghost?=null)
    private val geometry=TargetMarkerGeometry()
    private val started=System.nanoTime()
    @Volatile private var frame=Frame()
    private var initialized=false
    fun reset() {frame=Frame();geometry.reset();AdminTargetTextures.reset();BacktrackModels.reset()}
    fun initialize() {
        if(initialized)return;initialized=true
        //? if >= 26.1 {
        //? if >= 26.2 {
        LevelExtractionEvents.END_EXTRACTION.register { ctx ->
        //?} else {
        /*LevelRenderEvents.END_EXTRACTION.register { ctx ->
        *///?}
            val c=ctx.levelState().cameraRenderState
            frame=collect(delta(),AimVector(c.pos.x,c.pos.y,c.pos.z),c.orientation,
                Matrix4f(c.projectionMatrix).mul(c.viewRotationMatrix))
        }
        LevelRenderEvents.COLLECT_SUBMITS.register { ctx ->
            val current=frame;if(!valid(current))return@register
            BacktrackModels.submit(current.model,current.camera,ctx.levelState().cameraRenderState,ctx.poseStack(),ctx.submitNodeCollector())
            for((texture,mesh)in current.groups)ctx.submitNodeCollector().submitCustomGeometry(ctx.poseStack(),RenderTypes.entityTranslucent(texture)) {pose,consumer->mesh.render(pose,consumer)}
            for((texture,mesh)in current.transparent)ctx.submitNodeCollector().submitCustomGeometry(ctx.poseStack(),RenderTypes.textSeeThrough(texture)) {pose,consumer->mesh.render(pose,consumer)}
        }
        //?} elif >= 1.21.10 {
        /*WorldRenderEvents.END_EXTRACTION.register { frame=collectModern() }
        WorldRenderEvents.BEFORE_ENTITIES.register { ctx ->
            val current=frame;if(!valid(current))return@register
            BacktrackModels.submit(current.model,current.camera,ctx.worldState().cameraRenderState,ctx.matrices(),ctx.commandQueue())
            for((texture,mesh)in current.groups) {
                //? if >= 1.21.11 {
                val type=RenderTypes.entityTranslucent(texture)
                //?} else {
                /^val type=RenderType.entityTranslucent(texture)
                ^///?}
                ctx.commandQueue().submitCustomGeometry(ctx.matrices(),type) {pose,consumer->mesh.render(pose,consumer)}
            }
            for((texture,mesh)in current.transparent) {
                //? if >= 1.21.11 {
                val type=RenderTypes.textSeeThrough(texture)
                //?} else {
                /^val type=RenderType.textSeeThrough(texture)
                ^///?}
                ctx.commandQueue().submitCustomGeometry(ctx.matrices(),type) {pose,consumer->mesh.render(pose,consumer)}
            }
        }
        *///?} elif > 1.8.9 {
        /*WorldRenderEvents.AFTER_ENTITIES.register { ctx ->
            val current=collectModern();frame=current;if(!valid(current))return@register
            val pose=ctx.matrixStack()?.last()?:return@register;val consumers=ctx.consumers()?:return@register
            BacktrackModels.render(current.model,current.camera,ctx.matrixStack()!!,consumers)
            for((texture,mesh)in current.groups)mesh.render(pose,consumers.getBuffer(RenderType.entityTranslucent(texture)))
            for((texture,mesh)in current.transparent)mesh.render(pose,consumers.getBuffer(RenderType.textSeeThrough(texture)))
        }
        *///?}
    }
    private fun active()=NativeVisualRenderer.active()||AdminAimbot.active()||AdminBacktrack.active()||AdminTickBase.active()||AdminTpAura.active()||AdminScaffold.active()
    private fun valid(f: Frame)=active()&&f.world===AutoToolPlatform.world()
    //? if > 1.8.9 {
    private fun delta(): Float {
        //? if >= 1.21.10
        return Minecraft.getInstance().deltaTracker.getGameTimeDeltaPartialTick(false)
        //? if < 1.21.10
        //return Minecraft.getInstance().timer.getGameTimeDeltaPartialTick(false)
    }
    //?}
    //? if > 1.8.9 && < 26.1 {
    /*private fun collectModern(): Frame {
        val mc=Minecraft.getInstance();val camera=mc.gameRenderer.mainCamera;val delta=delta()
        //? if >= 1.21.11 {
        val p=camera.position()
        //?} else {
        /^val p=camera.position
        ^///?}
        val fov=(mc.gameRenderer as AdminCameraAccess).`badlion$fov`(camera,delta,true)
        val projection=mc.gameRenderer.getProjectionMatrix(fov).mul(Matrix4f().rotation(Quaternionf(camera.rotation()).conjugate()))
        return collect(delta,AimVector(p.x,p.y,p.z),camera.rotation(),projection)
    }
    *///?}
    private fun collect(partial: Float,camera: AimVector,rotation: Quaternionf,projection: Matrix4f): Frame {
        if(!active()) {geometry.reset();return Frame()}
        val target=AdminAimbot.selected() as? LivingEntity
        val o=AimbotOptions.snapshot().targetRendering
        val data=if(target!=null&&o.enabled) {
        //? if > 1.8.9 {
        val pos=AimVector(target.xOld+(target.x-target.xOld)*partial,target.yOld+(target.y-target.yOld)*partial,target.zOld+(target.z-target.zOld)*partial)
        MarkerTarget(target.id,pos,target.bbHeight.toDouble(),target.health,target.maxHealth,target.absorptionAmount,target.hurtTime,target.tickCount)
        //?} else {
        /*val pos=AimVector(target.prevX+(target.x-target.prevX)*partial,target.prevY+(target.y-target.prevY)*partial,target.prevZ+(target.z-target.prevZ)*partial)
        MarkerTarget(target.networkId,pos,target.height.toDouble(),target.health,target.maxHealth,target.absorption,target.damagedTimer,target.ticks)
        *///?}
        } else null
        val quads=(if(data!=null)geometry.world(o,data,partial,(System.nanoTime()-started)/1_000_000,System.currentTimeMillis(),rotation,AdminTargetTextures.image(o.image)) else emptyList())+
            BacktrackVisuals.quads(camera,partial)+TickBaseVisuals.quads(camera,partial)+NativeRouteVisuals.quads(camera)+ScaffoldVisuals.quads(camera)+
            (if(NativeVisualRenderer.active())NativeVisualRenderer.collect(partial,camera,rotation,projection) else emptyList())
        fun groups(noDepth: Boolean)=quads.filter {it.noDepth==noDepth}.groupBy {it.texture}.map {(name,parts)->
            Identifier.fromNamespaceAndPath(name.substringBefore(':'),name.substringAfter(':')) to AdminMarkerMesh(parts,camera)
        }
        return Frame(groups(false),groups(true),data,camera,projection,partial,AutoToolPlatform.world(),BacktrackModels.capture(camera))
    }
    /** Projection is captured with the world pass; targets behind the camera are rejected. */
    fun screen(height: Double,width: Int,screenHeight: Int): Pair<Float,Float>? {
        val f=frame;if(!valid(f)||f.target==null||!AdminAimbot.active())return null
        val p=f.target!!.pos+AimVector(0.0,height,0.0)-f.camera
        val projected=f.projection.transform(Vector4f(p.x.toFloat(),p.y.toFloat(),p.z.toFloat(),1f))
        if(projected.w<=0f||!projected.w.isFinite()||!projected.x.isFinite()||!projected.y.isFinite()||!projected.z.isFinite())return null
        val x=projected.x/projected.w;val y=projected.y/projected.w
        return (x+1)*width/2 to (1-y)*screenHeight/2
    }
    fun target(): MarkerTarget?=if(AdminAimbot.active())frame.takeIf(::valid)?.target else null
    fun partial()=frame.partial
    //? if = 1.8.9 {
    /*@JvmStatic fun renderLegacy(partial: Float) {
        val mc=Minecraft.getInstance();val camera=mc.getCamera()?:return
        if(!active())return
        val pos=AimVector(camera.prevX+(camera.x-camera.prevX)*partial,camera.prevY+(camera.y-camera.prevY)*partial,camera.prevZ+(camera.z-camera.prevZ)*partial)
        val rotation=Quaternionf().rotateY(Math.toRadians(-mc.entityRenderDispatcher.cameraYaw.toDouble()).toFloat()).rotateX(Math.toRadians(mc.entityRenderDispatcher.cameraPitch.toDouble()).toFloat())
        val view=BufferUtils.createFloatBuffer(16);val projection=BufferUtils.createFloatBuffer(16)
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX,view);GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX,projection)
        val current=collect(partial,pos,rotation,Matrix4f().set(projection).mul(Matrix4f().set(view)));frame=current
        if(!valid(current))return
        BacktrackModels.renderLegacy(current.model,pos)
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT or GL11.GL_COLOR_BUFFER_BIT or GL11.GL_DEPTH_BUFFER_BIT or GL11.GL_CURRENT_BIT)
        try {
            GL11.glDepthMask(false);GL11.glEnable(GL11.GL_BLEND);GL11.glBlendFunc(GL11.GL_SRC_ALPHA,GL11.GL_ONE_MINUS_SRC_ALPHA)
            GL11.glDisable(GL11.GL_CULL_FACE);GL11.glDisable(GL11.GL_LIGHTING)
            val pose=PoseStack().last();GL11.glEnable(GL11.GL_DEPTH_TEST)
            for((texture,mesh)in current.groups)VertexConsumer.draw(texture,false) {mesh.render(pose,it)}
            GL11.glDisable(GL11.GL_DEPTH_TEST)
            for((texture,mesh)in current.transparent)VertexConsumer.draw(texture,false) {mesh.render(pose,it)}
        } finally {GL11.glPopAttrib()}
        NativeVisualRenderer.render()
    }
    *///?}
}
