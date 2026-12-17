package org.polyfrost.polyplus.client.gui.preview

import org.polyfrost.polyplus.client.titans.TitansService
//? if > 1.8.9 {
import net.minecraft.client.Minecraft
import net.minecraft.world.item.Items
import net.minecraft.world.item.ItemStack
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.LivingEntity
//? if >= 1.21.10 {
import net.minecraft.client.renderer.entity.state.AvatarRenderState
import net.minecraft.client.model.HumanoidModel
import net.minecraft.world.item.ItemDisplayContext
//?}
//? if >= 26.3 {
import net.minecraft.core.Holder
import net.minecraft.core.component.DataComponentMap
import net.minecraft.core.component.DataComponents
import net.minecraft.world.item.Item
import net.minecraft.world.item.equipment.EquipmentAssets
import net.minecraft.world.item.equipment.Equippable
//?}

internal object TitansItemPreview {
    private fun stack(): ItemStack = when (val guest = TitansStudioPose.avatar()) {
        null -> selectedStack(TitansService.previewItemKind)
        else -> selectedStack(if (guest.look.wardrobeId("sword") != null) "sword" else if (guest.look.wardrobeId("bow") != null) "bow" else null)
    }
    private fun selectedStack(kind: String?): ItemStack = when (kind) {
        //? if >= 26.3 {
        "sword" -> previewStack(Items.DIAMOND_SWORD)
        "bow" -> previewStack(Items.BOW)
        //?} else {
        /*
        "sword" -> ItemStack(Items.DIAMOND_SWORD)
        "bow" -> ItemStack(Items.BOW)
        *///?}
        else -> ItemStack.EMPTY
    }

    //? if >= 26.3 {
    /** The main menu can render previews before Minecraft binds the item components from a world. */
    fun previewStack(item: Item, armorSlot: EquipmentSlot? = null): ItemStack {
        val registered = item.builtInRegistryHolder()
        if (registered.areComponentsBound()) return ItemStack(registered)

        val components = DataComponentMap.builder()
            .set(DataComponents.ITEM_MODEL, registered.key().identifier())
        if (armorSlot != null) {
            components.set(DataComponents.EQUIPPABLE, Equippable.builder(armorSlot)
                .setAsset(EquipmentAssets.NETHERITE).build())
        }
        return ItemStack(Holder.direct(item, components.build()))
    }
    //?}
    //? if >= 1.21.10 {
    fun apply(state: AvatarRenderState) {
        val mc = Minecraft.getInstance()
        val left = TitansService.previewLeftHand
        val stack = stack()
        //? if >= 1.21.11
        val target = if (left) state.leftHandItemState else state.rightHandItemState
        //? if < 1.21.11
        //val target = if (left) state.leftHandItem else state.rightHandItem
        if (!stack.isEmpty) {
            mc.itemModelResolver.updateForTopItem(target, stack,
            if (left) ItemDisplayContext.THIRD_PERSON_LEFT_HAND else ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, mc.level, mc.player, 0)
        //? if >= 1.21.11 {
        if (left) state.leftHandItemStack = stack else state.rightHandItemStack = stack
        //?}
            if (left) state.leftArmPose = HumanoidModel.ArmPose.ITEM else state.rightArmPose = HumanoidModel.ArmPose.ITEM
        }
        if (TitansStudioPose.scene?.motion == TitansStudioPose.Motion.BLOCK) {
            //? if >= 1.21.11
            val hand = state.leftHandItemState
            //? if < 1.21.11
            //val hand = state.leftHandItem
            //? if >= 26.3 {
            val shield = previewStack(Items.SHIELD)
            //?} else {
            /*val shield = ItemStack(Items.SHIELD)
            *///?}
            mc.itemModelResolver.updateForTopItem(hand, shield, ItemDisplayContext.THIRD_PERSON_LEFT_HAND, mc.level, mc.player, 0)
            //? if >= 1.21.11
            state.leftHandItemStack = shield
            state.leftArmPose = HumanoidModel.ArmPose.BLOCK
        }
    }
    //?} else {
    /*fun apply(player: LivingEntity) {
        player.setItemSlot(EquipmentSlot.MAINHAND, if (TitansService.previewLeftHand) ItemStack.EMPTY else stack())
        player.setItemSlot(EquipmentSlot.OFFHAND, if (TitansStudioPose.scene?.motion == TitansStudioPose.Motion.BLOCK) ItemStack(Items.SHIELD)
            else if (TitansService.previewLeftHand) stack() else ItemStack.EMPTY)
    }
    *///?}
}
//?}
