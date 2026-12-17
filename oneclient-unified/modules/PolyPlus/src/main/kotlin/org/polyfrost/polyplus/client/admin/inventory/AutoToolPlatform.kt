/* Native adapters for the LiquidBounce AutoTool port. GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin.inventory

import net.minecraft.client.Minecraft
import org.badlion.client.AdminFeatures
import org.polyfrost.polyplus.client.utils.ClientPlatform
//? if > 1.8.9 {
import net.minecraft.core.BlockPos
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.core.registries.Registries
//? if >= 26.1
import net.minecraft.world.inventory.ContainerInput as ClickType
//? if < 26.1
//import net.minecraft.world.inventory.ClickType
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.enchantment.EnchantmentHelper
import net.minecraft.world.item.enchantment.Enchantments
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket
//?} else {
/*import net.minecraft.util.math.BlockPos
import net.minecraft.block.state.BlockState
import net.minecraft.block.Block
import net.minecraft.item.ItemStack
import net.minecraft.enchantment.Enchantment
import net.minecraft.enchantment.EnchantmentHelper
import net.minecraft.network.packet.c2s.play.ClientStatusC2SPacket
import net.minecraft.network.packet.c2s.play.CloseInventoryMenuC2SPacket
*///?}

object AutoToolPlatform {
    fun world(): Any? {
        //? if > 1.8.9
        return Minecraft.getInstance().level
        //? if = 1.8.9
        //return Minecraft.getInstance().world
    }
    fun tickNumber(): Int {
        //? if > 1.8.9
        return Minecraft.getInstance().player?.tickCount ?: 0
        //? if = 1.8.9
        //return Minecraft.getInstance().player?.ticks ?: 0
    }
    fun sneaking(): Boolean {
        //? if > 1.8.9
        return Minecraft.getInstance().player?.isShiftKeyDown == true
        //? if = 1.8.9
        //return Minecraft.getInstance().player?.isSneaking == true
    }
    fun creative(): Boolean {
        //? if > 1.8.9
        return Minecraft.getInstance().player?.isCreative == true
        //? if = 1.8.9
        //return Minecraft.getInstance().player?.abilities?.creativeMode == true
    }
    fun usingItem() = Minecraft.getInstance().player?.isUsingItem == true
    fun moving(): Boolean {
        val options = Minecraft.getInstance().options
        //? if > 1.8.9
        return options.keyUp.isDown || options.keyDown.isDown || options.keyLeft.isDown || options.keyRight.isDown || options.keyJump.isDown
        //? if = 1.8.9
        //return options.forwardKey.isPressed || options.backKey.isPressed || options.leftKey.isPressed || options.rightKey.isPressed || options.jumpKey.isPressed
    }
    fun rotation(): Pair<Float, Float> {
        val player = Minecraft.getInstance().player ?: return 0f to 0f
        //? if > 1.8.9
        return player.yRot to player.xRot
        //? if = 1.8.9
        //return player.yaw to player.pitch
    }
    fun breaking(): Boolean {
        //? if > 1.8.9
        return Minecraft.getInstance().gameMode?.isDestroying == true
        //? if = 1.8.9
        //return Minecraft.getInstance().interactionManager?.isMiningBlock == true
    }
    fun state(pos: BlockPos): BlockState? {
        //? if > 1.8.9 {
        val level = Minecraft.getInstance().level ?: return null
        return if (level.isLoaded(pos)) level.getBlockState(pos) else null
        //?} else {
        /*val level = Minecraft.getInstance().world ?: return null
        return if (level.isChunkLoaded(pos)) level.getBlockState(pos) else null
        *///?}
    }
    fun id(state: BlockState): String {
        //? if > 1.8.9
        return BuiltInRegistries.BLOCK.getKey(state.block).toString()
        //? if = 1.8.9
        //return Block.REGISTRY.getKey(state.block).toString()
    }
    fun stack(slot: Int): ItemStack? = Minecraft.getInstance().player?.inventory?.getItem(slot)
    fun empty(stack: ItemStack?): Boolean {
        //? if > 1.8.9
        return stack == null || stack.isEmpty
        //? if = 1.8.9
        //return stack == null || stack.size <= 0
    }
    fun remaining(stack: ItemStack?): Int {
        if (stack == null) return Int.MAX_VALUE
        //? if > 1.8.9
        return if (stack.maxDamage <= 0) Int.MAX_VALUE else stack.maxDamage - stack.damageValue
        //? if = 1.8.9
        //return if (stack.maxDamage <= 0) Int.MAX_VALUE else stack.maxDamage - stack.damage
    }
    fun enchantment(stack: ItemStack?, silk: Boolean): Int {
        if (stack == null) return 0
        //? if > 1.8.9 {
        val level = Minecraft.getInstance().level ?: return 0
        val holder = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
            .getOrThrow(if (silk) Enchantments.SILK_TOUCH else Enchantments.EFFICIENCY)
        return EnchantmentHelper.getItemEnchantmentLevel(holder, stack)
        //?} else {
        /*return EnchantmentHelper.getLevel((if (silk) Enchantment.SILK_TOUCH else Enchantment.EFFICIENCY).id, stack)
        *///?}
    }
    fun speed(stack: ItemStack?, state: BlockState): Float {
        // Empty slots compete with tools just as upstream ItemStack.EMPTY does.
        if (empty(stack)) return 1f
        //? if > 1.8.9
        var result = stack!!.getDestroySpeed(state)
        //? if = 1.8.9
        //var result = stack!!.getMiningSpeed(state.block)
        val efficiency = enchantment(stack, false)
        if (result > 1 && efficiency != 0) result += (efficiency * efficiency + 1f).coerceIn(0f, 1024f)
        return result
    }
    fun playerInventoryActive(): Boolean {
        val player = Minecraft.getInstance().player ?: return false
        //? if > 1.8.9
        return player.containerMenu === player.inventoryMenu
        //? if = 1.8.9
        //return player.menu === player.playerMenu
    }
    fun inventoryScreenOpen(): Boolean {
        //? if > 1.8.9
        return ClientPlatform.currentScreen() is net.minecraft.client.gui.screens.inventory.InventoryScreen
        //? if = 1.8.9
        //return ClientPlatform.currentScreen() is net.minecraft.client.gui.screen.game.inventory.SurvivalInventoryScreen
    }
    fun openSilently(): Boolean {
        if (!AdminFeatures.enabled() || !playerInventoryActive()) return false
        // Only native pre-1.12 protocols have the open-inventory client status.
        //? if = 1.8.9
        //Minecraft.getInstance().networkHandler?.sendPacket(ClientStatusC2SPacket(ClientStatusC2SPacket.Status.OPEN_INVENTORY_ACHIEVEMENT))
        return true
    }
    fun closeSilently() {
        if (!AdminFeatures.enabled() || !playerInventoryActive() || inventoryScreenOpen()) return
        val mc = Minecraft.getInstance()
        //? if > 1.8.9
        mc.connection?.send(ServerboundContainerClosePacket(mc.player!!.inventoryMenu.containerId))
        //? if = 1.8.9
        //mc.networkHandler?.sendPacket(CloseInventoryMenuC2SPacket(mc.player!!.playerMenu.networkId))
    }
    fun swap(source: Int, destination: Int): Boolean {
        if (!AdminFeatures.enabled() || !playerInventoryActive() || source !in 9..35 || destination !in 0..8) return false
        val mc = Minecraft.getInstance()
        val player = mc.player ?: return false
        //? if > 1.8.9 {
        val mode = mc.gameMode ?: return false
        //? if >= 26.1
        mode.handleContainerInput(player.inventoryMenu.containerId, source, destination, ClickType.SWAP, player)
        //? if < 26.1
        //mode.handleInventoryMouseClick(player.inventoryMenu.containerId, source, destination, ClickType.SWAP, player)
        //?} else {
        /*val mode = mc.interactionManager ?: return false
        mode.clickSlot(player.playerMenu.networkId, source, destination, 2, player)
        *///?}
        return true
    }
}
