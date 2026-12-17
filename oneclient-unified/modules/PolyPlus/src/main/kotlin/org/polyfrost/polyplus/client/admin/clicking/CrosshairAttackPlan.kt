/* CrosshairAttacker state transitions from LiquidBounce 0.43.0.
 * Copyright (c) 2015 - 2026 CCBlueX. SPDX-License-Identifier: GPL-3.0-or-later.
 */
package org.polyfrost.polyplus.client.admin.clicking

/** Tick equivalent of the upstream suspending item-use wait/stop sequence. */
class CrosshairAttackPlan {
    private var waitingForItem = false
    private var resumeAt = Long.MIN_VALUE
    fun reset() { waitingForItem = false; resumeAt = Long.MIN_VALUE }

    fun canAttack(tick: Long, targetAndWeapon: Boolean, criticalReady: Boolean, usingItem: Boolean,
                  itemUse: String, delayPostStopUse: Int, stopUsing: () -> Unit): Boolean {
        require(itemUse in listOf("Wait", "Stop", "Ignore") && delayPostStopUse in 0..20)
        // A suspended invocation finishes its wait even if the crosshair moved away in the meantime.
        if (waitingForItem) {
            if (!usingItem) { waitingForItem = false; resumeAt = tick + delayPostStopUse + 1 }
            return false
        }
        if (tick < resumeAt || !targetAndWeapon || !criticalReady) return false
        if (!usingItem || itemUse == "Ignore") return true
        if (itemUse == "Wait") waitingForItem = true
        else { stopUsing(); resumeAt = tick + delayPostStopUse + 1 }
        return false
    }
}
