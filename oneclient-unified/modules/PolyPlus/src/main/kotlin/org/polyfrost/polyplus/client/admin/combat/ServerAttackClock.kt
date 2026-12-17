/* CombatManager / ServerObserver cooldown accounting from LiquidBounce 0.43.0.
 * Copyright (c) 2015 - 2026 CCBlueX. SPDX-License-Identifier: GPL-3.0-or-later.
 */
package org.polyfrost.polyplus.client.admin.combat

import kotlin.math.roundToInt

class ServerAttackClock(private val nanoTime: () -> Long = System::nanoTime) {
    private var resetAt = nanoTime()
    private var lastTimeUpdate = 0L
    private val intervals = ArrayDeque<Double>()
    var serverTps = Double.NaN
        private set
    fun resetAttack() { resetAt = nanoTime() }
    fun reset() { resetAttack(); lastTimeUpdate = 0; intervals.clear(); serverTps = Double.NaN }
    fun timeUpdate() {
        val now = nanoTime()
        if (lastTimeUpdate != 0L && now > lastTimeUpdate) {
            intervals.addLast((now - lastTimeUpdate) / 1_000_000.0)
            while (intervals.size > 15) intervals.removeFirst()
            serverTps = (20_000.0 / intervals.average()).coerceIn(0.0, 20.0)
        }
        lastTimeUpdate = now
    }
    fun tickSpeed(clientTickRate: Float) = if (serverTps.isNaN()) 1.0 else serverTps / clientTickRate.coerceAtLeast(1f)
    fun ticks(ticksAhead: Int = 0, clientTickRate: Float = 20f): Int =
        (((nanoTime() - resetAt) / 50_000_000.0 + ticksAhead) * tickSpeed(clientTickRate)).roundToInt()
    fun progress(delay: Float, ticksAhead: Int = 0, clientTickRate: Float = 20f) =
        (ticks(ticksAhead, clientTickRate) + 0.5f) / delay.coerceAtLeast(0.001f)
}

object AdminCombatClock {
    val clock = ServerAttackClock()
    @JvmStatic fun resetAttack() = clock.resetAttack()
    @JvmStatic fun timeUpdate() = clock.timeUpdate()
}
