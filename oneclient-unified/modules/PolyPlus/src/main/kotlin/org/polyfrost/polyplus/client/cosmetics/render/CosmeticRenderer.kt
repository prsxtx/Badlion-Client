package org.polyfrost.polyplus.client.cosmetics.render

//? if > 1.8.9 {
import net.minecraft.client.renderer.entity.LivingEntityRenderer
//?}
import org.polyfrost.polyplus.client.bedrock.render.BedrockAttachedModelRenderer
import org.polyfrost.polyplus.client.cosmetics.CosmeticEquipment
import org.polyfrost.polyplus.client.network.http.responses.BodySlot
import org.polyfrost.polyplus.client.render.PlayerRenderContext
import org.polyfrost.polyplus.client.render.PolyPlayerModel as PlayerModel
import org.polyfrost.polyplus.client.render.PoseStack
import org.polyfrost.polyplus.client.titans.TitansAttachments
import java.util.UUID

//? if >= 1.21.10 {
import net.minecraft.client.renderer.SubmitNodeCollector
import net.minecraft.client.renderer.entity.state.AvatarRenderState
//?}

//? if >= 1.21.4 && < 1.21.10 {
/*import net.minecraft.client.renderer.entity.state.PlayerRenderState
*///?}

//? if < 1.21.10 && > 1.8.9 {
/*import net.minecraft.client.renderer.MultiBufferSource
*///?}

//? if = 1.21.1 {
/*import net.minecraft.client.player.AbstractClientPlayer
*///?}

object CosmeticRenderer {

    //? if >= 1.21.10 {
    fun submit(
        poseStack: PoseStack,
        submitNodeCollector: SubmitNodeCollector,
        lightCoords: Int,
        state: AvatarRenderState,
        playerModel: PlayerModel,
        appearance: CosmeticAppearance,
    ) {
        val overlay = LivingEntityRenderer.getOverlayCoords(state, 0f)
        val draws = TitansAttachments.drawAppearance(
            appearance.owner, appearance.look, appearance.context, appearance.chest,
            appearance.helmet, appearance.hidden, appearance.cloth,
        )
        BedrockAttachedModelRenderer.submit(poseStack, submitNodeCollector, lightCoords, overlay, playerModel, draws)
    }
    //?} elif >= 1.21.4 {
    /*fun render(
        poseStack: PoseStack,
        bufferSource: MultiBufferSource,
        lightCoords: Int,
        state: PlayerRenderState,
        playerModel: PlayerModel,
        equipment: CosmeticEquipment,
        particleColor: Int?,
        chestplateEquipped: Boolean,
        hiddenSlots: Set<BodySlot>,
        owner: UUID? = null,
        helmetEquipped: Boolean = false,
    ) {
        val renderContext = PlayerRenderContext.from(state)
        if (renderContext.isInvisible) return
        val overlay = LivingEntityRenderer.getOverlayCoords(state, 0f)
        val draws = draws(equipment, renderContext, particleColor, chestplateEquipped, hiddenSlots, owner, helmetEquipped)
        BedrockAttachedModelRenderer.render(poseStack, bufferSource, lightCoords, overlay, playerModel, draws)
    }
    *///?} elif > 1.8.9 {
    /*fun render(
        poseStack: PoseStack,
        bufferSource: MultiBufferSource,
        lightCoords: Int,
        player: AbstractClientPlayer,
        renderContext: PlayerRenderContext,
        playerModel: PlayerModel,
        equipment: CosmeticEquipment,
        particleColor: Int?,
        chestplateEquipped: Boolean,
        hiddenSlots: Set<BodySlot>,
        owner: UUID? = null,
        helmetEquipped: Boolean = false,
    ) {
        if (renderContext.isInvisible) return
        val overlay = LivingEntityRenderer.getOverlayCoords(player, 0f)
        val draws = draws(equipment, renderContext, particleColor, chestplateEquipped, hiddenSlots, owner, helmetEquipped)
        BedrockAttachedModelRenderer.render(poseStack, bufferSource, lightCoords, overlay, playerModel, draws)
    }
    *///?} else {
    /*fun render(
        poseStack: PoseStack,
        lightCoords: Int,
        renderContext: PlayerRenderContext,
        playerModel: PlayerModel,
        equipment: CosmeticEquipment,
        particleColor: Int?,
        chestplateEquipped: Boolean,
        hiddenSlots: Set<BodySlot>,
        owner: UUID? = null,
        helmetEquipped: Boolean = false,
    ) {
        if (renderContext.isInvisible) return
        val draws = draws(equipment, renderContext, particleColor, chestplateEquipped, hiddenSlots, owner, helmetEquipped)
        BedrockAttachedModelRenderer.render(poseStack, lightCoords, 0, playerModel, draws)
    }
    *///?}

    private fun draws(
        equipment: CosmeticEquipment,
        renderContext: PlayerRenderContext,
        particleColor: Int?,
        chestplateEquipped: Boolean,
        hiddenSlots: Set<BodySlot>,
        owner: UUID? = null,
        helmetEquipped: Boolean = false,
    ): List<BedrockAttachedModelRenderer.DrawCall> =
        TitansAttachments.draws(owner, renderContext, chestplateEquipped, helmetEquipped, hiddenSlots)
}
