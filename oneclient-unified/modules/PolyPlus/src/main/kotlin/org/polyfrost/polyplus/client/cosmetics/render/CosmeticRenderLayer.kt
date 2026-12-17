package org.polyfrost.polyplus.client.cosmetics.render

import java.util.UUID
import org.polyfrost.polyplus.client.titans.TitansAttachments

//? if > 1.8.9 {
import net.minecraft.client.player.AbstractClientPlayer
import net.minecraft.client.renderer.entity.RenderLayerParent
import net.minecraft.client.renderer.entity.layers.RenderLayer
import net.minecraft.world.entity.EquipmentSlot
import org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig
import org.polyfrost.polyplus.client.cosmetics.CosmeticCatalog
import org.polyfrost.polyplus.client.cosmetics.CosmeticEquipment
import org.polyfrost.polyplus.client.cosmetics.access.PlayerCosmeticsAccess
import org.polyfrost.polyplus.client.gui.preview.PlayerPreviewRenderer
import org.polyfrost.polyplus.client.network.http.responses.BodySlot
import org.polyfrost.polyplus.client.render.PolyPlayerModel as PlayerModel
import org.polyfrost.polyplus.client.render.PoseStack

//? if >= 1.21.10 {
import net.minecraft.client.renderer.SubmitNodeCollector
import net.minecraft.client.renderer.entity.state.AvatarRenderState
import org.badlion.titans.cosmetics.Selection
import org.polyfrost.polyplus.client.bedrock.render.BedrockAttachedModelRenderer.DrawCall
import org.polyfrost.polyplus.client.cosmetics.CapeResolver
import org.polyfrost.polyplus.client.render.PlayerRenderContext
import org.polyfrost.polyplus.client.titans.TitansCloth
import org.polyfrost.polyplus.client.titans.TitansService
//?}

//? if >= 1.21.4 {
import net.minecraft.client.Minecraft
//?}

//? if >= 1.21.4 && < 1.21.10 {
/*import net.minecraft.client.renderer.entity.state.PlayerRenderState
*///?}

//? if < 1.21.10 {
/*import net.minecraft.client.renderer.MultiBufferSource
*///?}

//? if = 1.21.1 {
/*import org.polyfrost.polyplus.client.render.PlayerRenderContext
*///?}

//? if >= 1.21.10 {
class CosmeticRenderLayer(renderer: RenderLayerParent<AvatarRenderState, PlayerModel>) :
    RenderLayer<AvatarRenderState, PlayerModel>(renderer) {

    companion object {
        @JvmStatic
        fun extract(player: AbstractClientPlayer, state: AvatarRenderState) {
            val target = state as AvatarCosmeticRenderAccess
            target.`polyplus$setCosmeticAppearance`(null)
            if (org.polyfrost.polyplus.client.admin.visual.VisualModels.capturing) return
            if (state.isInvisible || state.isSpectator || PlayerPreviewRenderer.isRenderingPreview()) return

            val owner = player.uuid
            val look = TitansService.profile(owner)
            state.skin = CapeResolver.applyCapeForLook(owner, player.gameProfile, state.skin, look, hideForCloth = false)
            val managedCape = CapeResolver.isManagedCape(state.skin)
            if (managedCape) state.showCape = true
            if (look == null || (!look.hasEquippedAppearance() && !look.hasPremium())) return

            val context = PlayerRenderContext.from(state)
            val chest = !player.getItemBySlot(EquipmentSlot.CHEST).isEmpty
            val helmet = !player.getItemBySlot(EquipmentSlot.HEAD).isEmpty
            val hidden = hiddenSlotsFor(player)
            val cloth = if (managedCape) TitansCloth.drawsForLook(owner, look, context, chest, hidden) else emptyList()
            // The native cape remains visible until the asynchronous cloth mesh is ready.
            if (cloth.isNotEmpty()) state.skin = CapeResolver.withoutCape(state.skin)
            target.`polyplus$setCosmeticAppearance`(CosmeticAppearance(owner, look, context, chest, helmet, hidden, cloth))
        }
    }

    override fun submit(
        poseStack: PoseStack,
        submitNodeCollector: SubmitNodeCollector,
        lightCoords: Int,
        state: AvatarRenderState,
        yRot: Float,
        xRot: Float,
    ) {
        if (org.polyfrost.polyplus.client.admin.visual.VisualModels.capturing) return
        if (state.isInvisible || state.isSpectator) return
        val appearance = (state as AvatarCosmeticRenderAccess).`polyplus$cosmeticAppearance`() ?: previewAppearance(state) ?: return
        CosmeticRenderer.submit(poseStack, submitNodeCollector, lightCoords, state, parentModel, appearance)
    }

    private fun previewAppearance(state: AvatarRenderState): CosmeticAppearance? {
        if (!PlayerPreviewRenderer.isRenderingPreview()) return null
        val owner = PlayerPreviewRenderer.previewTitansOwner(state.id) ?: return null
        val look = TitansService.profile(owner) ?: return null
        val context = PlayerRenderContext.from(state)
        val hidden = emptySet<BodySlot>()
        val cloth = TitansCloth.drawsForLook(owner, look, context, false, hidden)
        return CosmeticAppearance(owner, look, context, false, false, hidden, cloth)
    }
}

/** An avatar's resolved look and equipment, captured before the layer is submitted. */
data class CosmeticAppearance(
    val owner: UUID,
    val look: Selection,
    val context: PlayerRenderContext,
    val chest: Boolean,
    val helmet: Boolean,
    val hidden: Set<BodySlot>,
    val cloth: List<DrawCall>,
)

interface AvatarCosmeticRenderAccess {
    fun `polyplus$cosmeticAppearance`(): CosmeticAppearance?
    fun `polyplus$setCosmeticAppearance`(appearance: CosmeticAppearance?)
}
//?} elif >= 1.21.4 {
/*class CosmeticRenderLayer(renderer: RenderLayerParent<PlayerRenderState, PlayerModel>) :
    RenderLayer<PlayerRenderState, PlayerModel>(renderer) {

    override fun render(
        poseStack: PoseStack,
        bufferSource: MultiBufferSource,
        lightCoords: Int,
        state: PlayerRenderState,
        yRot: Float,
        xRot: Float,
    ) {
        if (org.polyfrost.polyplus.client.admin.visual.VisualModels.capturing) return
        val equipment = resolveEquipment(state.id) ?: return
        if (equipment.equipped().isEmpty() && !TitansAttachments.has(resolveOwner(state.id))) return
        CosmeticRenderer.render(poseStack, bufferSource, lightCoords, state, parentModel, equipment, resolveParticleColor(state.id), resolveChestplateEquipped(state.id), resolveHiddenSlots(state.id), resolveOwner(state.id), playerFor(state.id)?.getItemBySlot(EquipmentSlot.HEAD)?.isEmpty == false)
    }
}
*///?} else {
/*class CosmeticRenderLayer(renderer: RenderLayerParent<AbstractClientPlayer, PlayerModel>) :
    RenderLayer<AbstractClientPlayer, PlayerModel>(renderer) {

    override fun render(
        poseStack: PoseStack,
        bufferSource: MultiBufferSource,
        lightCoords: Int,
        player: AbstractClientPlayer,
        limbSwing: Float,
        limbSwingAmount: Float,
        partialTicks: Float,
        ageInTicks: Float,
        yRot: Float,
        xRot: Float,
    ) {
        if (org.polyfrost.polyplus.client.admin.visual.VisualModels.capturing) return
        val equipment = resolveEquipment(player) ?: return
        if (equipment.equipped().isEmpty() && !TitansAttachments.has(player.uuid)) return
        val renderContext = PlayerRenderContext.from(player, partialTicks, limbSwingAmount, ageInTicks)
        CosmeticRenderer.render(poseStack, bufferSource, lightCoords, player, renderContext, parentModel, equipment, resolveParticleColor(player), resolveChestplateEquipped(player), resolveHiddenSlots(player), player.uuid, !player.getItemBySlot(EquipmentSlot.HEAD).isEmpty)
    }
}
*///?}

//? if >= 1.21.4 && < 1.21.10 {
private fun playerFor(entityId: Int): AbstractClientPlayer? =
    Minecraft.getInstance().level?.getEntity(entityId) as? AbstractClientPlayer

private fun resolveOwner(entityId: Int): UUID? =
    if (PlayerPreviewRenderer.previewEquipment(entityId) != null) PlayerPreviewRenderer.previewTitansOwner(entityId) else playerFor(entityId)?.uuid

private fun resolveEquipment(entityId: Int): CosmeticEquipment? {
    PlayerPreviewRenderer.previewEquipment(entityId)?.let { return it }
    val entity = playerFor(entityId) ?: return null
    if (entity !is PlayerCosmeticsAccess) return null
    return entity.`polyplus$cosmeticEquipment`()
}

private fun resolveParticleColor(entityId: Int): Int? =
    PlayerPreviewRenderer.previewParticleColor(entityId)
        ?: playerFor(entityId)?.let { CosmeticCatalog.getParticleColor(it.uuid) }

private fun resolveChestplateEquipped(entityId: Int): Boolean =
    playerFor(entityId)?.getItemBySlot(EquipmentSlot.CHEST)?.isEmpty == false

private fun resolveHiddenSlots(entityId: Int): Set<BodySlot> =
    playerFor(entityId)?.let(::hiddenSlotsFor) ?: emptySet()
//?} elif < 1.21.4 {
/*private fun resolveEquipment(player: AbstractClientPlayer): CosmeticEquipment? {
    PlayerPreviewRenderer.previewEquipment(player.id)?.let { return it }
    if (player !is PlayerCosmeticsAccess) return null
    return player.`polyplus$cosmeticEquipment`()
}

private fun resolveParticleColor(player: AbstractClientPlayer): Int? =
    PlayerPreviewRenderer.previewParticleColor(player.id)
        ?: CosmeticCatalog.getParticleColor(player.uuid)

private fun resolveChestplateEquipped(player: AbstractClientPlayer): Boolean =
    !player.getItemBySlot(EquipmentSlot.CHEST).isEmpty

private fun resolveHiddenSlots(player: AbstractClientPlayer): Set<BodySlot> = hiddenSlotsFor(player)
*///?}

private fun hiddenSlotsFor(player: AbstractClientPlayer): Set<BodySlot> {
    val hidden = BodySlot.entries.filterNotTo(mutableSetOf()) { PolyPlusCosmeticsConfig.isVisible(it, player.uuid) }
    if (PolyPlusCosmeticsConfig.hideHeadCosmeticsWithHelmet && !player.getItemBySlot(EquipmentSlot.HEAD).isEmpty) {
        hidden += BodySlot.Hat
    }
    if (PolyPlusCosmeticsConfig.hideFeetCosmeticsWithBoots && !player.getItemBySlot(EquipmentSlot.FEET).isEmpty) {
        hidden += BodySlot.Boots
    }
    return hidden
}
//?}

//? if = 1.8.9 {
/*import net.minecraft.client.entity.living.player.ClientPlayerEntity
import net.minecraft.client.render.entity.PlayerRenderer
import net.minecraft.client.render.entity.layer.EntityRenderLayer
import org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig
import org.polyfrost.polyplus.client.cosmetics.CosmeticCatalog
import org.polyfrost.polyplus.client.cosmetics.access.PlayerCosmeticsAccess
import org.polyfrost.polyplus.client.network.http.responses.BodySlot
import org.polyfrost.polyplus.client.render.PlayerRenderContext
import org.polyfrost.polyplus.client.render.PoseStack

class CosmeticRenderLayer(private val renderer: PlayerRenderer) : EntityRenderLayer<ClientPlayerEntity> {
    override fun render(
        player: ClientPlayerEntity,
        walkAnimationProgress: Float,
        walkAnimationSpeed: Float,
        tickDelta: Float,
        bob: Float,
        yaw: Float,
        pitch: Float,
        scale: Float,
    ) {
        if (org.polyfrost.polyplus.client.admin.visual.VisualModels.capturing) return
        val equipment = (player as PlayerCosmeticsAccess).`polyplus$cosmeticEquipment`()
        if (equipment.equipped().isEmpty() && !TitansAttachments.has(player.uuid)) return
        val renderContext = PlayerRenderContext.from(player, tickDelta, walkAnimationSpeed, bob)
        val light = if (player.isOnFire) 0xF000F0 else player.getLightLevel(tickDelta)
        CosmeticRenderer.render(
            PoseStack(),
            light,
            renderContext,
            renderer.getModel(),
            equipment,
            CosmeticCatalog.getParticleColor(player.uuid),
            player.getArmor(CHEST) != null,
            hiddenSlotsFor(player),
            player.uuid,
            player.getArmor(HEAD) != null,
        )
    }

    override fun colorsWhenDamaged(): Boolean = true

    private fun hiddenSlotsFor(player: ClientPlayerEntity): Set<BodySlot> {
        val hidden = BodySlot.entries.filterNotTo(mutableSetOf()) { PolyPlusCosmeticsConfig.isVisible(it, player.uuid) }
        if (PolyPlusCosmeticsConfig.hideHeadCosmeticsWithHelmet && player.getArmor(HEAD) != null) {
            hidden += BodySlot.Hat
        }
        if (PolyPlusCosmeticsConfig.hideFeetCosmeticsWithBoots && player.getArmor(FEET) != null) {
            hidden += BodySlot.Boots
        }
        return hidden
    }

    private companion object {
        const val FEET = 0
        const val CHEST = 2
        const val HEAD = 3
    }
}
*///?}
