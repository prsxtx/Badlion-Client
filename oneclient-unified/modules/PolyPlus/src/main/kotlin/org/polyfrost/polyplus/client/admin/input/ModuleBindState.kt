/* ModuleManager BindAction state transitions from LiquidBounce 0.43.0.
 * Copyright (c) 2015 - 2026 CCBlueX. SPDX-License-Identifier: GPL-3.0-or-later.
 */
package org.polyfrost.polyplus.client.admin.input

class ModuleBindState {
    private var before: Boolean? = null
    private var repeating = false
    private var pressedAt = 0L
    fun reset() { before = null; repeating = false; pressedAt = 0 }
    fun press(action: String, enabled: Boolean, now: Long): Boolean {
        require(action in listOf("Toggle", "Hold", "Smart"))
        before = enabled; repeating = false; pressedAt = now
        return if (action == "Toggle") !enabled else true
    }
    fun repeat() { if (before != null) repeating = true }
    fun release(action: String, enabled: Boolean, now: Long, mouse: Boolean): Boolean {
        val previous = before
        val result = when (action) {
            "Hold" -> false
            "Smart" -> if (previous == null) enabled else if (repeating || mouse && now - pressedAt >= 200) false else !previous
            else -> enabled
        }
        reset()
        return result
    }
    fun held() = before != null
}
