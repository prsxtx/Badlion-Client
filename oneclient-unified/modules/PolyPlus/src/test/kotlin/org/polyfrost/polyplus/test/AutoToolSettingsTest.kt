package org.polyfrost.polyplus.client.admin

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class AutoToolSettingsTest {
    @Test fun `defaults preserve upstream selectors filters and delays`() {
        val settings = AutoToolSettings().validate()
        assertEquals("Dynamic", settings.selector)
        assertEquals("Blacklist", settings.filter)
        assertEquals("Whitelist", settings.silkFilter)
        assertEquals(20, settings.swapBackDelay)
        assertEquals(0, settings.switchDelay)
        assertEquals(50, settings.startDelayMin); assertEquals(100, settings.startDelayMax)
        assertEquals(100, settings.clickDelayMin); assertEquals(200, settings.clickDelayMax)
        assertEquals(50, settings.closeDelayMin); assertEquals(100, settings.closeDelayMax)
        assertEquals(0.2f, settings.slotMultiplier)
        assertFalse(settings.considerInventory); assertFalse(settings.ignoreDurability)
        assertEquals(setOf("minecraft:ender_chest", "minecraft:glowstone", "minecraft:sea_lantern", "minecraft:turtle_egg"),
            AutoToolSettings.ids(settings.silkBlocks))
    }
    @Test fun `inverted timing and chance ranges are rejected before applying settings`() {
        listOf<(AutoToolSettings) -> Unit>(
            { it.startDelayMin = 101 }, { it.clickDelayMax = 99 }, { it.closeDelayMin = 101 },
            { it.missChanceMin = 1 }, { it.missChanceMax = 101 }, { it.startDelayMax = 1001 },
        ).forEach { mutate -> assertThrows(IllegalArgumentException::class.java) { AutoToolSettings().also(mutate).validate() } }
    }
    @Test fun `unbounded or invalid values cannot enter native adapters`() {
        listOf<(AutoToolSettings) -> Unit>(
            { it.staticSlot = 9 }, { it.swapBackDelay = 0 }, { it.switchDelay = -1 },
            { it.bedDistance = Float.NaN }, { it.bedDistance = 51f }, { it.slotMultiplier = Float.POSITIVE_INFINITY },
            { it.selector = "Unknown" }, { it.filter = "Unknown" }, { it.blocks = "../../file" },
            { it.silkFilter = "Unknown" }, { it.blocks = "minecraft:Stone" },
        ).forEach { mutate -> assertThrows(IllegalArgumentException::class.java) { AutoToolSettings().also(mutate).validate() } }
    }
    @Test fun `block lists accept the same registry IDs across whitespace and delimiters`() {
        assertEquals(setOf("minecraft:stone", "minecraft:dirt", "minecraft:oak_log"),
            AutoToolSettings.ids("minecraft:stone, minecraft:dirt\nminecraft:stone; minecraft:oak_log"))
        assertTrue(AutoToolSettings.ids("").isEmpty())
    }
}
