/* BlinkEspModel native rendering, LiquidBounce 0.43.0, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin.backtrack

import net.minecraft.client.Minecraft
import org.polyfrost.polyplus.client.admin.AdminBacktrack
import org.polyfrost.polyplus.client.admin.BacktrackOptions
import org.polyfrost.polyplus.client.admin.aiming.AimVector
import org.polyfrost.polyplus.client.admin.aiming.TargetRenderingOptions
import kotlin.math.roundToInt
//? if >= 1.21.10 {
import net.minecraft.world.entity.Entity
import net.minecraft.client.renderer.entity.EntityRenderer
import net.minecraft.client.renderer.entity.state.EntityRenderState
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState
import net.minecraft.client.renderer.SubmitNodeCollector
import com.mojang.blaze3d.vertex.PoseStack
//? if >= 26.1 {
import net.minecraft.client.renderer.state.level.CameraRenderState
//?} else {
/*import net.minecraft.client.renderer.state.CameraRenderState
*///?}
//?} elif > 1.8.9 {
/*import net.minecraft.world.entity.Entity
import net.minecraft.client.renderer.MultiBufferSource
import com.mojang.blaze3d.vertex.PoseStack
*///?} else {
/*import net.minecraft.entity.Entity
import net.minecraft.client.render.platform.GLX
import net.minecraft.client.render.platform.GlStateManager
import org.lwjgl.opengl.GL11
*///?}

/** An independent native state avoids overwriting the real entity renderer's cached state. */
internal object BacktrackModels {
    fun reset() {
        //? if = 1.8.9 {
        /*LegacyModelOutline.close()
        *///?} elif < 1.21.10 {
        /*ModernModelOutline.close()
        *///?}
    }
    data class Ghost(val entity: Entity,val position: AimVector,val light: Int,val outline: Int,
        //? if >= 1.21.10
        val state: EntityRenderState,
    )
    fun scaleLight(packed: Int,percent: Int): Int {
        val scale=percent.coerceIn(0,100)/100f
        return (((packed ushr 4 and 15)*scale).roundToInt() shl 4) or
            (((packed ushr 20 and 15)*scale).roundToInt() shl 20)
    }
    fun capture(camera: AimVector): Ghost? {
        val options=BacktrackOptions.snapshot()
        if(options.esp!="Model")return null
        val entity=AdminBacktrack.trackedEntity()?:return null
        val position=AdminBacktrack.trackedPosition()?:return null
        val outline=TargetRenderingOptions.argb(options.modelOutline)
        val mc=Minecraft.getInstance()
        //? if >= 1.21.10 {
        @Suppress("UNCHECKED_CAST")
        val renderer=mc.entityRenderDispatcher.getRenderer(entity) as EntityRenderer<Entity,EntityRenderState>
        val state=renderer.createRenderState()
        renderer.extractRenderState(entity,state,0f)
        state.x=position.x;state.y=position.y;state.z=position.z
        state.distanceToCameraSq=position.distanceToSqr(camera)
        state.lightCoords=scaleLight(state.lightCoords,options.modelLightPercent)
        if(outline ushr 24!=0)state.outlineColor=outline
        if(state is LivingEntityRenderState) {state.bodyRot=entity.yRot;state.yRot=0f;state.xRot=entity.xRot}
        return Ghost(entity,position,state.lightCoords,outline,state)
        //?} elif > 1.8.9 {
        /*return Ghost(entity,position,scaleLight(mc.entityRenderDispatcher.getPackedLightCoords(entity,0f),options.modelLightPercent),outline)
        *///?} else {
        /*return Ghost(entity,position,scaleLight(entity.getLightLevel(0f),options.modelLightPercent),outline)
        *///?}
    }
    //? if >= 1.21.10 {
    fun submit(ghost: Ghost?,camera: AimVector,state: CameraRenderState,pose: PoseStack,collector: SubmitNodeCollector) {
        if(ghost==null||!AdminBacktrack.active())return
        val p=ghost.position-camera
        Minecraft.getInstance().entityRenderDispatcher.submit(ghost.state,state,p.x,p.y,p.z,pose,collector)
    }
    //?} elif > 1.8.9 {
    /*fun render(ghost: Ghost?,camera: AimVector,pose: PoseStack,consumers: MultiBufferSource) {
        if(ghost==null||!AdminBacktrack.active())return
        val mc=Minecraft.getInstance();val p=ghost.position-camera
        val renderer=mc.entityRenderDispatcher.getRenderer(ghost.entity)
        pose.pushPose()
        try {
            pose.translate(p.x,p.y,p.z)
            renderer.render(ghost.entity,ghost.entity.yRot,0f,pose,consumers,ghost.light)
            ModernModelOutline.render(ghost,pose)
        }finally{pose.popPose()}
    }
    *///?} else {
    /*fun renderLegacy(ghost: Ghost?,camera: AimVector) {
        if(ghost==null||!AdminBacktrack.active())return
        val mc=Minecraft.getInstance();val p=ghost.position-camera
        val previous=LegacyModelState();GL11.glPushMatrix()
        try {
            GLX.multiTexCoord2f(GLX.GL_TEXTURE1,(ghost.light and 65535).toFloat(),(ghost.light ushr 16).toFloat())
            GlStateManager.color4f(1f,1f,1f,1f)
            mc.entityRenderDispatcher.getRenderer<Entity>(ghost.entity).render(ghost.entity,p.x,p.y,p.z,ghost.entity.yaw,0f)
            LegacyModelOutline.render(ghost,camera)
        } finally {GL11.glPopMatrix();previous.restore()}
    }
    *///?}
}
