/*
 * SilentHotbar state transitions ported from LiquidBounce 0.43.0.
 * Copyright (c) 2015 - 2026 CCBlueX
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.polyfrost.polyplus.client.admin.inventory

/**
 * Minecraft-independent selection plan used by the inventory/placement ports.
 * The native adapter must check live authority before it applies any plan.
 * A plan alone never mutates an inventory or sends a packet.
 */
class HotbarPlan {
    private data class Selection(val slot: Int, val requester: Any?, val duration: Int, val clientSlot: Int)
    private var selection: Selection? = null
    private var elapsed = 0

    fun serverSlot(realSelectedSlot: Int): Int = selection?.slot ?: realSelectedSlot
    fun clientSlot(realSelectedSlot: Int): Int = selection?.clientSlot ?: realSelectedSlot
    fun modifiedBy(requester: Any?): Boolean = selection?.requester === requester
    val modified: Boolean get() = selection != null

    fun select(requester: Any?, slot: Int, duration: Int, realSelectedSlot: Int,
               allowed: (Any?, Int) -> Boolean = { _, _ -> true }): Boolean {
        require(slot in 0..8) { "Invalid hotbar slot: $slot" }
        if (!allowed(requester, slot)) return false
        selection = Selection(slot, requester, duration, clientSlot(realSelectedSlot))
        elapsed = 0
        return true
    }

    fun reset(requester: Any?) {
        if (modifiedBy(requester)) selection = null
    }

    fun clear() { selection = null; elapsed = 0 }

    fun tick() {
        val active = selection ?: return
        if (elapsed >= active.duration) { selection = null; return }
        elapsed++
    }
}
