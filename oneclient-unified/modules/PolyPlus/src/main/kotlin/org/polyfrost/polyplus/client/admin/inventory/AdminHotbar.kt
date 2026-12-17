/* SilentHotbar adaptation from LiquidBounce 0.43.0, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin.inventory

import net.minecraft.client.Minecraft
import org.badlion.client.AdminFeatures
//? if > 1.8.9 {
import net.minecraft.world.entity.player.Inventory
//?} else {
/*import net.minecraft.entity.living.player.PlayerInventory as Inventory
*///?}

object AdminHotbar {
    private val plan = HotbarPlan()
    private var player: Any? = null
    private var world: Any? = null

    private fun sameContext(): Boolean {
        val mc = Minecraft.getInstance()
        //? if > 1.8.9
        val currentWorld = mc.level
        //? if = 1.8.9
        //val currentWorld = mc.world
        return mc.player != null && mc.player === player && currentWorld != null && currentWorld === world && AdminFeatures.enabled()
    }
    fun tick() {
        if (!sameContext()) clear() else plan.tick()
    }
    fun clear() { plan.clear(); player = null; world = null }
    fun reset(owner: Any) = plan.reset(owner)
    fun realSlot(): Int = (Minecraft.getInstance().player?.inventory as? NativeInventoryAccess)?.`badlion$realSelectedSlot`() ?: 0
    fun select(owner: Any, slot: Int, duration: Int): Boolean {
        if (!AdminFeatures.enabled()) return false
        val mc = Minecraft.getInstance()
        val current = mc.player ?: return false
        //? if > 1.8.9
        val level = mc.level ?: return false
        //? if = 1.8.9
        //val level = mc.world ?: return false
        if (!sameContext()) { plan.clear(); player = current; world = level }
        return plan.select(owner, slot, duration, realSlot())
    }
    @JvmStatic fun serverSlot(original: Int): Int = if (sameContext()) plan.serverSlot(original) else original
    @JvmStatic fun hasSelection(): Boolean = plan.modified && sameContext()
    @JvmStatic fun inventorySlot(inventory: Inventory, original: Int): Int =
        if (Minecraft.getInstance().player?.inventory === inventory) serverSlot(original) else original
}
