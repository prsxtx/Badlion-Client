/* TriggerBot / CrosshairAttacker options from LiquidBounce 0.43.0.
 * Copyright (c) 2015 - 2026 CCBlueX. SPDX-License-Identifier: GPL-3.0-or-later.
 */
package org.polyfrost.polyplus.client.admin

import org.polyfrost.polyplus.client.PolyPlusConfig
import org.polyfrost.polyplus.client.admin.clicking.AttackClicker

class TriggerBotSettings {
    var clicker = AttackClicker.Options()
    var onItemUse = "Wait"
    var weapons: Set<String> = setOf("Any")
    var criticals = "Smart"
    var delayPostStopUse = 0
    fun validate() {
        clicker.validate()
        require(onItemUse in listOf("Wait", "Stop", "Ignore"))
        require(criticals in listOf("Smart", "Ignore", "Always"))
        require(weapons.isNotEmpty() && WEAPONS.containsAll(weapons))
        require(delayPostStopUse in 0..20)
    }
    companion object {
        val WEAPONS = listOf("Any", "Sword", "Axe", "Mace", "Spear", "Pickaxe", "Shovel", "Hoe", "Knockback", "FireAspect")
    }
}

object TriggerBotOptions {
    private val options = AdminJsonOptions(TriggerBotSettings::class.java, ::TriggerBotSettings,
        TriggerBotSettings::validate, { PolyPlusConfig.adminTriggerBotJson }, { PolyPlusConfig.adminTriggerBotJson = it })
    fun snapshot() = options.snapshot()
    fun draft() = options.draft()
    fun save(value: TriggerBotSettings) = options.save(value)
}
