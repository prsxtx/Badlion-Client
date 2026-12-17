/* Clicker / ItemCooldown adapted from LiquidBounce 0.43.0.
 * Copyright (c) 2015 - 2026 CCBlueX. SPDX-License-Identifier: GPL-3.0-or-later.
 */
package org.polyfrost.polyplus.client.admin.clicking

import java.util.Random
import java.util.function.IntPredicate

/** Shared key scheduler. Native input is queued by the caller, then consumed by Minecraft. */
class AttackClicker(private val random: Random = Random()) {
    class Options {
        var technique = "Human"
        var cpsMin = 11
        var cpsMax = 14
        var maxPerTick = 2
        var minimumCooldownMin = 1f
        var minimumCooldownMax = 1f
        var missCooldown = true

        fun validate() {
            require(technique in listOf("Human", "Constant"))
            require(cpsMin in 1..30 && cpsMax in cpsMin..30 && maxPerTick in 1..5)
            require(minimumCooldownMin.isFinite() && minimumCooldownMax.isFinite())
            require(minimumCooldownMin in 0f..2f && minimumCooldownMax in minimumCooldownMin..2f)
        }
    }

    private var options = Options()
    private val human = HumanClickTiming()
    private val plan = ClickPlan(ClickTiming { history, combo, cps, rng ->
        (if (options.technique == "Human") human else ConstantClickTiming).nextInterval(history, combo, cps, rng)
    }, random)
    private var nextCooldown = 1f
    private var cooldown: (Int) -> Float = { 1f }
    var clickAmount: Int? = null
        private set
    var ticksSinceLastClick = 0
        private set

    fun beginTick(now: Long, settings: Options, hasCooldown: Boolean, progress: (Int) -> Float) {
        settings.validate()
        options = settings
        cooldown = progress
        ticksSinceLastClick++
        clickAmount = null
        plan.cps = settings.cpsMin..settings.cpsMax
        plan.maxPerTick = settings.maxPerTick
        plan.enforced = IntPredicate { tick ->
            hasCooldown && progress(tick) >= nextCooldown && progress(tick - 1) < nextCooldown
        }
        plan.tick(now)
    }

    fun reset(now: Long, settings: Options) {
        settings.validate()
        options = settings
        nextCooldown = randomCooldown()
        ticksSinceLastClick = 0
        clickAmount = null
        plan.reset(now)
    }

    fun willClickAt(tick: Int = 1) = plan.clicksAt(tick) > 0
    fun getClickAmount(tick: Int = 0) = plan.clicksAt(tick)
    fun pressedByPlayer() = plan.pressedByPlayer()
    fun pressedBy(leader: AttackClicker, now: Long) = plan.pressedBy(leader.plan, now)

    fun click(missTime: () -> Int, queuePress: () -> Boolean): Int {
        val count = plan.consume({ (!options.missCooldown || missTime() <= 0) && cooldown(0) >= nextCooldown }) {
            queuePress().also { success ->
                if (success) { nextCooldown = randomCooldown(); ticksSinceLastClick = 0 }
            }
        }
        clickAmount = (clickAmount ?: 0) + count
        return count
    }

    private fun randomCooldown() = options.minimumCooldownMin +
        random.nextFloat() * (options.minimumCooldownMax - options.minimumCooldownMin)
}
