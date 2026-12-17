@file:OptIn(org.polyfrost.oneconfig.api.ui.v1.ExperimentalOneConfigUiApi::class)
package org.polyfrost.polyplus.client.gui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.badlion.client.AdminFeatures
import org.polyfrost.oneconfig.api.ui.v1.components.Chip
import org.polyfrost.oneconfig.api.ui.v1.theme.OneConfigTheme
import org.polyfrost.polyplus.client.admin.AdminAutoTool
import org.polyfrost.polyplus.client.admin.AutoToolOptions
import org.polyfrost.polyplus.client.gui.wardrobe.WardrobeTextField

@Composable
internal fun AutoToolSettingsCard() {
    val theme = OneConfigTheme.current
    var expanded by remember { mutableStateOf(false) }
    var enabled by remember { mutableStateOf(AdminAutoTool.enabled) }
    val settings = remember { AutoToolOptions.draft() }
    var revision by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("") }
    // Read the revision in this scope so writes to plain draft fields recompose the controls.
    @Suppress("UNUSED_VARIABLE") val observed = revision
    fun change(work: () -> Unit) { if (AdminFeatures.enabled()) { work(); revision++; status = "Unsaved changes" } }
    @Composable fun toggle(label: String, value: Boolean, set: (Boolean) -> Unit) {
        Chip(label, selected = value) { change { set(!value) } }
    }
    @Composable fun choice(label: String, value: String, choices: List<String>, set: (String) -> Unit) {
        SocialText(label, color = theme.textColorSecondary, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            choices.forEach { option -> Chip(option, selected = value == option) { change { set(option) } } }
        }
    }
    @Composable fun number(label: String, value: Number, min: Double, max: Double, set: (String) -> Unit) {
        var text by remember(label) { mutableStateOf(value.toString()) }
        val valid = text.toDoubleOrNull()?.let { it.isFinite() && it in min..max } == true
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SocialText(label, color = theme.textColorSecondary, fontSize = 12.sp)
            WardrobeTextField(text, { draft ->
                if (AdminFeatures.enabled()) {
                    text = draft
                    draft.toDoubleOrNull()?.takeIf { it.isFinite() && it in min..max }?.let { change { set(draft) } }
                }
            }, "$min–$max", Modifier.width(160.dp), maxLength = 12)
        }
        if (!valid) SocialText("Enter a value from $min to $max", color = theme.textColorSecondary, fontSize = 11.sp)
    }
    @Composable fun blockList(label: String, value: String, set: (String) -> Unit) {
        SocialText(label, color = theme.textColorSecondary, fontSize = 12.sp)
        WardrobeTextField(value, { change { set(it) } }, "minecraft:stone,minecraft:obsidian", Modifier.fillMaxWidth(), maxLength = 32768)
    }
    Column(Modifier.fillMaxWidth().background(theme.componentBackground, ppShape(8.dp))
        .border(1.dp, theme.borderColor, ppShape(8.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SocialText("AutoTool", color = theme.textColor, fontSize = 17.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(if (enabled) "Enabled" else "Disabled", selected = enabled) {
                    if (AdminFeatures.enabled()) { AdminAutoTool.setEnabled(!enabled); enabled = AdminAutoTool.enabled }
                }
                Chip("Settings", selected = expanded) { expanded = !expanded }
            }
        }
        SocialText("Automatically choose the best tool to mine a block.", color = theme.textColorSecondary, fontSize = 12.sp)
        AdminBindControls("AutoTool")
        if (expanded) {
            choice("Tool Selector", settings.selector, listOf("Dynamic", "Static")) { settings.selector = it }
            if (settings.selector == "Static") number("Slot (0–8)", settings.staticSlot, 0.0, 8.0) { settings.staticSlot = it.toDouble().toInt() }
            if (settings.selector == "Dynamic") {
                toggle("Ignore Durability", settings.ignoreDurability) { settings.ignoreDurability = it }
                toggle("Consider Inventory", settings.considerInventory) { settings.considerInventory = it }
            }
            choice("Block Filter", settings.filter, listOf("Whitelist", "Blacklist")) { settings.filter = it }
            blockList("Blocks", settings.blocks) { settings.blocks = it }
            toggle("Silk Touch Handler", settings.silkTouchHandler) { settings.silkTouchHandler = it }
            if (settings.silkTouchHandler) {
                choice("Silk Touch Filter", settings.silkFilter, listOf("Whitelist", "Blacklist")) { settings.silkFilter = it }
                blockList("Silk Touch Blocks", settings.silkBlocks) { settings.silkBlocks = it }
            }
            number("Swap Back Delay (ticks)", settings.swapBackDelay, 1.0, 100.0) { settings.swapBackDelay = it.toDouble().toInt() }
            number("Switch Delay (ticks)", settings.switchDelay, 0.0, 100.0) { settings.switchDelay = it.toDouble().toInt() }
            toggle("Require Sneaking", settings.requireSneaking) { settings.requireSneaking = it }
            toggle("Not During Combat", settings.notDuringCombat) { settings.notDuringCombat = it }
            toggle("Require Near Bed", settings.requireNearBed) { settings.requireNearBed = it }
            if (settings.requireNearBed) number("Bed Distance", settings.bedDistance, 3.0, 50.0) { settings.bedDistance = it.toFloat() }
            if (settings.considerInventory && settings.selector == "Dynamic") {
                SocialText("Inventory Constraints", color = theme.textColor, fontSize = 15.sp)
                number("Start Delay min (ms)", settings.startDelayMin, 0.0, 1000.0) { settings.startDelayMin = it.toDouble().toInt() }
                number("Start Delay max (ms)", settings.startDelayMax, 0.0, 1000.0) { settings.startDelayMax = it.toDouble().toInt() }
                number("Click Delay min (ms)", settings.clickDelayMin, 0.0, 1000.0) { settings.clickDelayMin = it.toDouble().toInt() }
                number("Click Delay max (ms)", settings.clickDelayMax, 0.0, 1000.0) { settings.clickDelayMax = it.toDouble().toInt() }
                number("Close Delay min (ms)", settings.closeDelayMin, 0.0, 1000.0) { settings.closeDelayMin = it.toDouble().toInt() }
                number("Close Delay max (ms)", settings.closeDelayMax, 0.0, 1000.0) { settings.closeDelayMax = it.toDouble().toInt() }
                number("Miss Chance min (%)", settings.missChanceMin, 0.0, 100.0) { settings.missChanceMin = it.toDouble().toInt() }
                number("Miss Chance max (%)", settings.missChanceMax, 0.0, 100.0) { settings.missChanceMax = it.toDouble().toInt() }
                number("Slot Multiplier", settings.slotMultiplier, 0.0, 1.0) { settings.slotMultiplier = it.toFloat() }
                toggle("No Movement", settings.noMovement) { settings.noMovement = it }
                toggle("No Rotation", settings.noRotation) { settings.noRotation = it }
                toggle("Not Using Item", settings.notUsingItem) { settings.notUsingItem = it }
                toggle("Not Breaking", settings.notBreaking) { settings.notBreaking = it }
                toggle("Not During Combat (inventory)", settings.inventoryNotDuringCombat) { settings.inventoryNotDuringCombat = it }
            }
            Chip("Save settings", selected = false) {
                status = runCatching { if (AutoToolOptions.save(settings)) "Saved" else "Admin confirmation required" }
                    .getOrElse { "Check ranges and block IDs" }
            }
            if (status.isNotEmpty()) SocialText(status, color = theme.textColorSecondary, fontSize = 12.sp)
        }
    }
}
