package org.polyfrost.polyplus.client.bedrock.render

import net.minecraft.resources.Identifier
import org.polyfrost.polyplus.client.bedrock.model.BedrockEffectModel
import org.polyfrost.polyplus.client.bedrock.playback.BoneTransform
import org.polyfrost.polyplus.client.render.PolyPlayerModel as PlayerModel
import org.polyfrost.polyplus.client.render.PoseStack

//? if >= 1.21.11 {
import net.minecraft.client.renderer.rendertype.RenderTypes
//?}

//? if >= 1.21.10 {
import net.minecraft.client.renderer.SubmitNodeCollector
//?}

//? if < 1.21.11 && > 1.8.9 {
/*import net.minecraft.client.renderer.RenderType
*///?}

//? if < 1.21.10 && > 1.8.9 {
/*import net.minecraft.client.renderer.MultiBufferSource
*///?}

//? if = 1.8.9
//import org.polyfrost.polyplus.client.render.VertexConsumer

object BedrockAttachedModelRenderer {
    data class DrawCall(
        val model: BedrockEffectModel,
        val texture: Identifier,
        val sample: Map<String, BoneTransform>,
        val poseWeight: Float,
        val color: Int = -1,
        val translucent: Boolean = false,
        val backOffset: Float = 0f,
        val scale: Float = 1f,
        val textureVScale: Float = 1f,
        val textureVOffset: Float = 0f,
        val lightOverride: Int? = null,
    )

    private fun prepare(draw: DrawCall) {
        draw.model.resetPose()
        if (draw.sample.isNotEmpty()) {
            draw.model.applyPose(draw.sample, draw.poseWeight)
        }
    }

    //? if >= 1.21.10 {
    fun submit(
        poseStack: PoseStack,
        submitNodeCollector: SubmitNodeCollector,
        lightCoords: Int,
        overlayCoords: Int,
        playerModel: PlayerModel,
        draws: Iterable<DrawCall>,
    ) {
        for (draw in draws) {
            //? if >= 26.1 {
            val renderType = if (draw.translucent) RenderTypes.entityTranslucent(draw.texture) else RenderTypes.entityCutout(draw.texture)
            //?} elif >= 1.21.11 {
            /*val renderType = if (draw.translucent) RenderTypes.entityTranslucent(draw.texture) else RenderTypes.entityCutoutNoCull(draw.texture)
            *///?} else {
            /*val renderType = if (draw.translucent) RenderType.entityTranslucent(draw.texture) else RenderType.entityCutoutNoCull(draw.texture)
            *///?}

            for (attachment in draw.model.attachments) {
                poseStack.pushPose()
                attachment.attachBone.translateAndRotateChain(playerModel, poseStack)
                if (draw.backOffset != 0f) {
                    poseStack.translate(0f, 0f, draw.backOffset)
                }
                if (draw.scale != 1f) {
                    poseStack.scale(draw.scale, draw.scale, draw.scale)
                }

                val light = draw.lightOverride ?: lightCoords
                val bone = attachment.rootBone
                if (draw.model.meshOnly) {
                    // The collector captures the transformed pose. Only the immutable mesh is read later.
                    bone.resetPose()
                    draw.sample[bone.name]?.let { bone.applyTransform(it, draw.poseWeight) }
                    bone.translateAndRotate(poseStack)
                    submitNodeCollector.submitCustomGeometry(poseStack, renderType) { pose, buffer ->
                        bone.mesh.render(pose, buffer, light, overlayCoords, draw.color, draw.textureVScale, draw.textureVOffset)
                    }
                } else {
                    submitNodeCollector.submitCustomGeometry(poseStack, renderType) { basePose, buffer ->
                        // A deferred draw restores its own pose even when another avatar shares its model.
                        prepare(draw)
                        val localStack = PoseStack()
                        localStack.last().set(basePose)
                        bone.render(localStack, buffer, light, overlayCoords, draw.color, draw.textureVScale, draw.textureVOffset)
                    }
                }

                poseStack.popPose()
            }
        }
    }
    //?} elif > 1.8.9 {
    /*fun render(
        poseStack: PoseStack,
        bufferSource: MultiBufferSource,
        lightCoords: Int,
        overlayCoords: Int,
        playerModel: PlayerModel,
        draws: Iterable<DrawCall>,
    ) {
        for (draw in draws) {
            prepare(draw)
            val renderType = if (draw.translucent) RenderType.entityTranslucent(draw.texture) else RenderType.entityCutoutNoCull(draw.texture)
            val buffer = bufferSource.getBuffer(renderType)

            for (attachment in draw.model.attachments) {
                poseStack.pushPose()
                attachment.attachBone.translateAndRotateChain(playerModel, poseStack)
                if (draw.backOffset != 0f) {
                    poseStack.translate(0f, 0f, draw.backOffset)
                }
                if (draw.scale != 1f) {
                    poseStack.scale(draw.scale, draw.scale, draw.scale)
                }
                attachment.rootBone.render(
                    poseStack,
                    buffer,
                    draw.lightOverride ?: lightCoords,
                    overlayCoords,
                    draw.color,
                    draw.textureVScale,
                    draw.textureVOffset,
                )
                poseStack.popPose()
            }
        }
    }
    *///?} else {
    /*fun render(
        poseStack: PoseStack,
        lightCoords: Int,
        overlayCoords: Int,
        playerModel: PlayerModel,
        draws: Iterable<DrawCall>,
    ) {
        // Adjacent surfaces often share the same palette texture. Keep their
        // original order but submit one tessellator batch per material run.
        val iterator=draws.iterator()
        var pending: DrawCall?=if(iterator.hasNext())iterator.next() else null
        while(pending!=null) {
            val first=pending?:break
            pending=null
            VertexConsumer.draw(first.texture, first.translucent) { buffer ->
                var draw=first
                while(true) {
                prepare(draw)
                for (attachment in draw.model.attachments) {
                    poseStack.pushPose()
                    attachment.attachBone.translateAndRotateChain(playerModel, poseStack)
                    if (draw.backOffset != 0f) {
                        poseStack.translate(0f, 0f, draw.backOffset)
                    }
                    if (draw.scale != 1f) {
                        poseStack.scale(draw.scale, draw.scale, draw.scale)
                    }
                    attachment.rootBone.render(
                        poseStack,
                        buffer,
                        draw.lightOverride ?: lightCoords,
                        overlayCoords,
                        draw.color,
                        draw.textureVScale,
                        draw.textureVOffset,
                    )
                    poseStack.popPose()
                }
                if(!iterator.hasNext())break
                val next=iterator.next()
                if(next.texture!=first.texture||next.translucent!=first.translucent){pending=next;break}
                draw=next
                }
            }
        }
    }
    *///?}
}
