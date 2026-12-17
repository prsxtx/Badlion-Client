/* AutoTool and anchored inventory swaps adapted from LiquidBounce 0.43.0.
 * Copyright (c) 2015 - 2026 CCBlueX. SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.polyfrost.polyplus.client.admin

import net.minecraft.client.Minecraft
import org.badlion.client.AdminFeatures
import org.polyfrost.polyplus.client.admin.inventory.AdminHotbar
import org.polyfrost.polyplus.client.admin.inventory.AutoToolPlatform as Native
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random
//? if > 1.8.9
import net.minecraft.core.BlockPos
//? if = 1.8.9
//import net.minecraft.util.math.BlockPos

object AdminAutoTool {
    @Volatile var enabled = false
        private set
    private var player: Any? = null
    private var world: Any? = null
    private var breakingPos: BlockPos? = null
    private var started = 0
    private var combatTicks = 0
    private var previousRotation = 0f to 0f
    private var requested: Int? = null
    private var anchor: Int? = null
    private var restoreSource: Int? = null
    private var idle = 0
    private var lastTouch = 0
    private var actionAt = 0L
    private var closeAt = 0L
    private var cursor: Pair<Double, Double>? = null
    private var opened = false

    fun setEnabled(value: Boolean) {
        reset()
        enabled = value && AdminFeatures.enabled("autotool")
        player = Minecraft.getInstance().player
        world = Native.world()
    }
    @JvmStatic fun active(): Boolean = enabled && AdminFeatures.enabled("autotool") && Minecraft.getInstance().player != null
    fun reset() {
        enabled = false
        AdminHotbar.reset(this)
        breakingPos = null; requested = null; anchor = null; restoreSource = null
        idle = 0; lastTouch = 0; started = 0; actionAt = 0; closeAt = 0; cursor = null; opened = false
        player = null; world = null; combatTicks = 0
        AdminBeds.clear()
    }
    @JvmStatic fun attacked() { if (active()) combatTicks = 40 }
    @JvmStatic fun cancelBreaking() { requested = null }

    @JvmStatic fun switchToBreakBlock(pos: BlockPos) {
        if (!active()) return
        val settings = AutoToolOptions.snapshot()
        if (settings.switchDelay > 0) {
            if (breakingPos != pos) { breakingPos = pos; started = Native.tickNumber() }
            if (Native.tickNumber() - started < settings.switchDelay) return
        }
        if (settings.notDuringCombat && combatTicks > 0 || settings.requireSneaking && !Native.sneaking() ||
            settings.requireNearBed && !AdminBeds.matches(settings.bedDistance)) {
            if (settings.considerInventory) requested = null
            return
        }
        val state = Native.state(pos) ?: return
        val id = Native.id(state)
        if ((id in AutoToolSettings.ids(settings.blocks)) == (settings.filter == "Blacklist")) return
        if (settings.selector == "Static") {
            AdminHotbar.select(this, settings.staticSlot, settings.swapBackDelay)
            return
        }
        if (Native.creative()) { requested = null; return }
        val silk = settings.silkTouchHandler && id in AutoToolSettings.ids(settings.silkBlocks)
        val selected = AdminHotbar.serverSlot(AdminHotbar.realSlot())
        val best = (0..if (settings.considerInventory) 35 else 8).filter { slot ->
            val stack = Native.stack(slot)
            (settings.ignoreDurability || Native.remaining(stack) > 2) &&
                (!silk || (settings.silkFilter == "Blacklist") == (Native.enchantment(stack, true) == 0))
        }.maxWithOrNull(compareBy<Int> { Native.speed(Native.stack(it), state) }
            .thenBy { if (it < 9) 1 else 0 }
            .thenBy { if (it == selected) Int.MAX_VALUE else -abs(selected - it) })
        when {
            best == null -> requested = null
            best < 9 -> {
                requested = null; touch()
                AdminHotbar.select(this, best, settings.swapBackDelay)
            }
            settings.considerInventory -> { requested = best; touch() }
        }
    }
    private fun touch() { idle = 0; lastTouch = Native.tickNumber() }
    fun tick() {
        if (!active()) { if (enabled) reset(); return }
        if (player !== Minecraft.getInstance().player || world !== Native.world()) { reset(); return }
        val settings = AutoToolOptions.snapshot()
        if (settings.requireNearBed) AdminBeds.tick(settings.bedDistance) else AdminBeds.clear()
        if (combatTicks > 0) combatTicks--
        if (!settings.considerInventory || settings.selector != "Dynamic") {
            requested = null; anchor = null; restoreSource = null
        } else processInventory(settings)
        previousRotation = Native.rotation()
    }
    private fun random(min: Int, max: Int) = Random.nextInt(min, max + 1)
    private fun requirements(settings: AutoToolSettings): Boolean = Native.playerInventoryActive() &&
        (!settings.noMovement || !Native.moving()) && (!settings.noRotation || Native.rotation() == previousRotation) &&
        (!settings.notUsingItem || !Native.usingItem()) && (!settings.notBreaking || !Native.breaking()) &&
        (!settings.inventoryNotDuringCombat || combatTicks <= 0)

    private fun processInventory(settings: AutoToolSettings) {
        val now = System.nanoTime()
        if (lastTouch != Native.tickNumber()) idle++
        val source = requested ?: restoreSource?.takeIf { idle > settings.swapBackDelay }
        if (source == null) {
            if (opened && closeAt != 0L && now >= closeAt && requirements(settings)) {
                Native.closeSilently(); opened = false; closeAt = 0; cursor = null
            }
            return
        }
        if (!requirements(settings)) return
        if (!opened) {
            if (!Native.openSilently()) return
            opened = true; cursor = null
            actionAt = now + random(settings.startDelayMin, settings.startDelayMax) * 1_000_000L
        }
        if (now < actionAt) return
        val hotbar = anchor ?: (0..8).firstOrNull { Native.empty(Native.stack(it)) }
            ?: AdminHotbar.serverSlot(AdminHotbar.realSlot())
        // Same 18-pixel slot grid as InventoryManager; start at the inventory center without a visible cursor.
        val next = (source % 9).toDouble() to (source / 9).toDouble()
        val from = cursor ?: (4.0 to 2.0)
        val distance = hypot(next.first - from.first, next.second - from.second)
        if (cursor != next) {
            val base = if (cursor == null) random(settings.startDelayMin, settings.startDelayMax)
                       else random(settings.clickDelayMin, settings.clickDelayMax)
            actionAt = now + (base * distance * settings.slotMultiplier).toLong() * 1_000_000L
            cursor = next
            if (now < actionAt) return
        }
        // Upstream MissChance intentionally has no effect for player-inventory slots.
        // Its performMissClick implementation supports container slots only.
        if (!active() || !Native.swap(source, hotbar)) return
        if (requested != null) {
            if (restoreSource == null) restoreSource = source
            anchor = hotbar; requested = null; touch()
        } else { anchor = null; restoreSource = null; idle = 0 }
        actionAt = now + random(settings.clickDelayMin, settings.clickDelayMax) * 1_000_000L
        closeAt = actionAt + random(settings.closeDelayMin, settings.closeDelayMax) * 1_000_000L
    }
}
