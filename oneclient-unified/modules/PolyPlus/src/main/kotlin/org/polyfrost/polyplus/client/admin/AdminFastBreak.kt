/*
 * FastBreak behavior ported from LiquidBounce 0.43.0 ModuleFastBreak.
 * Copyright (c) 2015 - 2026 CCBlueX
 * Copyright (c) 2026 Badlion client contributors (platform and authority adaptation)
 * SPDX-License-Identifier: GPL-3.0-or-later
 * See third-party/liquidbounce/COPYING and NOTICE.
 */
package org.polyfrost.polyplus.client.admin

import net.minecraft.client.Minecraft
import org.badlion.client.AdminFeatures
import org.polyfrost.polyplus.client.PolyPlusConfig
//? if > 1.8.9 {
import net.minecraft.tags.ItemTags
//?} else {
/*import net.minecraft.item.ToolItem
import net.minecraft.item.HoeItem
*///?}

object AdminFastBreak {
    // Enabled state belongs to this live identity; configuration files never grant authority.
    @Volatile var enabled = false
        private set

    fun setEnabled(value: Boolean) {
        enabled = value && AdminFeatures.enabled("fastbreak")
    }

    fun reset() { enabled = false }

    @JvmStatic fun permitted(): Boolean = enabled && AdminFeatures.enabled("fastbreak") && Minecraft.getInstance().player != null

    @JvmStatic fun active(): Boolean {
        if (!permitted()) return false
        val player = Minecraft.getInstance().player ?: return false
        if (!PolyPlusConfig.adminFastBreakOnlyTool) return true
        // Upstream's isMiningTool is exactly axes, pickaxes, shovels and hoes (not swords/shears).
        //? if > 1.8.9 {
        val stack = player.mainHandItem
        return stack.`is`(ItemTags.AXES) || stack.`is`(ItemTags.PICKAXES) ||
            stack.`is`(ItemTags.SHOVELS) || stack.`is`(ItemTags.HOES)
        //?} else {
        /*val item = player.itemInHand?.item ?: return false
        return item is ToolItem || item is HoeItem
        *///?}
    }

    @JvmStatic fun breakDamage(): Float = PolyPlusConfig.adminFastBreakDamage
        .takeIf { it.isFinite() }?.coerceIn(0.1f, 1f) ?: 0.8f

    @JvmStatic fun abortAnother(): Boolean =
        PolyPlusConfig.adminFastBreakMode == 1 && active()
}
