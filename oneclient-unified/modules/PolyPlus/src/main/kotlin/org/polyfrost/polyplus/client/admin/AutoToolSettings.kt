/* AutoTool option layout adapted from LiquidBounce 0.43.0, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin

import com.google.gson.Gson
import com.google.gson.JsonParser
import org.badlion.client.AdminFeatures
import org.polyfrost.polyplus.client.PolyPlusConfig

class AutoToolSettings {
    var selector = "Dynamic"
    var staticSlot = 0
    var ignoreDurability = false
    var considerInventory = false
    var filter = "Blacklist"
    var blocks = ""
    var silkTouchHandler = false
    var silkFilter = "Whitelist"
    var silkBlocks = "minecraft:ender_chest,minecraft:glowstone,minecraft:sea_lantern,minecraft:turtle_egg"
    var swapBackDelay = 20
    var switchDelay = 0
    var requireSneaking = false
    var notDuringCombat = false
    var requireNearBed = false
    var bedDistance = 10f
    var startDelayMin = 50
    var startDelayMax = 100
    var clickDelayMin = 100
    var clickDelayMax = 200
    var closeDelayMin = 50
    var closeDelayMax = 100
    var missChanceMin = 0
    var missChanceMax = 0
    var slotMultiplier = 0.2f
    var noMovement = false
    var noRotation = false
    var notUsingItem = false
    var notBreaking = false
    var inventoryNotDuringCombat = false

    fun validate(): AutoToolSettings {
        require(selector in listOf("Dynamic", "Static"))
        require(staticSlot in 0..8 && swapBackDelay in 1..100 && switchDelay in 0..100)
        require(filter in listOf("Whitelist", "Blacklist") && silkFilter in listOf("Whitelist", "Blacklist"))
        require(bedDistance.isFinite() && bedDistance in 3f..50f)
        require(slotMultiplier.isFinite() && slotMultiplier in 0f..1f)
        for ((min, max) in listOf(startDelayMin to startDelayMax, clickDelayMin to clickDelayMax, closeDelayMin to closeDelayMax))
            require(min in 0..1000 && max in min..1000)
        require(missChanceMin in 0..100 && missChanceMax in missChanceMin..100)
        for (value in listOf(blocks, silkBlocks)) {
            require(value.length <= 32768)
            require(ids(value).all { it.matches(Regex("[a-z0-9_.-]+:[a-z0-9_./-]+")) })
        }
        return this
    }

    companion object {
        fun ids(value: String): Set<String> = value.split(',', '\n', ' ', ';').map(String::trim).filter(String::isNotEmpty).toSet()
    }
}

/** Immutable snapshots at the runtime boundary; saved options cannot enable or authorize a module. */
object AutoToolOptions {
    private val gson = Gson()
    private var encoded: String? = null
    private var current = AutoToolSettings()
    fun snapshot(): AutoToolSettings {
        val value = PolyPlusConfig.adminAutoToolJson
        if (value != encoded) {
            current = runCatching {
                require(value.length <= 65536)
                // Merge on defaults so omitted fields from an older config keep upstream defaults.
                val defaults = gson.toJsonTree(AutoToolSettings()).asJsonObject
                JsonParser().parse(value).asJsonObject.entrySet().forEach { (key, entry) ->
                    require(defaults.has(key)) { "Unknown AutoTool option: $key" }
                    defaults.add(key, entry)
                }
                gson.fromJson(defaults, AutoToolSettings::class.java).validate()
            }.getOrElse { AutoToolSettings() }
            encoded = value
        }
        return current
    }
    fun draft(): AutoToolSettings = gson.fromJson(gson.toJson(snapshot()), AutoToolSettings::class.java)
    fun save(value: AutoToolSettings): Boolean {
        if (!AdminFeatures.enabled()) return false
        val json = gson.toJson(value.validate())
        PolyPlusConfig.adminAutoToolJson = json
        PolyPlusConfig.save()
        encoded = null
        return true
    }
}
