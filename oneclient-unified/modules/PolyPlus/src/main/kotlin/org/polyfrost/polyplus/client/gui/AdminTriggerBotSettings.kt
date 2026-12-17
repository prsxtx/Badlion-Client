@file:OptIn(org.polyfrost.oneconfig.api.ui.v1.ExperimentalOneConfigUiApi::class)
package org.polyfrost.polyplus.client.gui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.badlion.client.AdminFeatures
import org.polyfrost.oneconfig.api.ui.v1.components.Chip
import org.polyfrost.oneconfig.api.ui.v1.theme.OneConfigTheme
import org.polyfrost.polyplus.client.admin.AdminTriggerBot
import org.polyfrost.polyplus.client.admin.TriggerBotOptions
import org.polyfrost.polyplus.client.admin.TriggerBotSettings
import org.polyfrost.polyplus.client.admin.combat.AdminTargets
import org.polyfrost.polyplus.client.admin.combat.TargetSettings
import org.polyfrost.polyplus.client.gui.wardrobe.WardrobeTextField

@Composable
internal fun TriggerBotSettingsCard() {
    val theme = OneConfigTheme.current
    var expanded by remember { mutableStateOf(false) }
    var enabled by remember { mutableStateOf(AdminTriggerBot.enabled) }
    val settings = remember { TriggerBotOptions.draft() }
    var revision by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("") }
    @Suppress("UNUSED_VARIABLE") val observed = revision
    LaunchedEffect(Unit) { while (true) { enabled = AdminTriggerBot.enabled; delay(100) } }
    fun change(work: () -> Unit) { if (AdminFeatures.enabled()) { work(); revision++; status = "Unsaved changes" } }
    @Composable fun choice(label: String, value: String, choices: List<String>, set: (String) -> Unit) {
        SocialText(label, color = theme.textColorSecondary, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            choices.forEach { entry -> Chip(entry, selected = value == entry) { change { set(entry) } } }
        }
    }
    @Composable fun number(label: String, value: Number, min: Double, max: Double, integer: Boolean = true, set: (Double) -> Unit) {
        var text by remember(label) { mutableStateOf(value.toString()) }
        fun parsed(draft: String) = draft.toDoubleOrNull()?.takeIf { it.isFinite() && it in min..max && (!integer || it % 1.0 == 0.0) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SocialText(label, color = theme.textColorSecondary, fontSize = 12.sp)
            WardrobeTextField(text, { draft ->
                if (AdminFeatures.enabled()) { text = draft; parsed(draft)?.let { change { set(it) } } }
            }, "$min–$max", Modifier.width(160.dp), maxLength = 12)
        }
        if (parsed(text) == null) SocialText("Enter ${if (integer) "an integer" else "a value"} from $min to $max", color = theme.textColorSecondary, fontSize = 11.sp)
    }
    Column(Modifier.fillMaxWidth().background(theme.componentBackground, ppShape(8.dp))
        .border(1.dp, theme.borderColor, ppShape(8.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SocialText("TriggerBot", color = theme.textColor, fontSize = 17.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(if (enabled) "Enabled" else "Disabled", selected = enabled) {
                    if (AdminFeatures.enabled()) { AdminTriggerBot.setEnabled(!enabled); enabled = AdminTriggerBot.enabled }
                }
                Chip("Settings", selected = expanded) { expanded = !expanded }
            }
        }
        SocialText("Attack the target under the crosshair.", color = theme.textColorSecondary, fontSize = 12.sp)
        AdminBindControls("TriggerBot")
        if (expanded) {
            choice("Click technique", settings.clicker.technique, listOf("Human", "Constant")) { settings.clicker.technique = it }
            number("CPS min", settings.clicker.cpsMin, 1.0, 30.0) { settings.clicker.cpsMin = it.toInt() }
            number("CPS max", settings.clicker.cpsMax, 1.0, 30.0) { settings.clicker.cpsMax = it.toInt() }
            number("Max per tick", settings.clicker.maxPerTick, 1.0, 5.0) { settings.clicker.maxPerTick = it.toInt() }
            number("Item cooldown min", settings.clicker.minimumCooldownMin, 0.0, 2.0, false) { settings.clicker.minimumCooldownMin = it.toFloat() }
            number("Item cooldown max", settings.clicker.minimumCooldownMax, 0.0, 2.0, false) { settings.clicker.minimumCooldownMax = it.toFloat() }
            Chip("Miss cooldown", selected = settings.clicker.missCooldown) { change { settings.clicker.missCooldown = !settings.clicker.missCooldown } }
            choice("On item use", settings.onItemUse, listOf("Wait", "Stop", "Ignore")) { settings.onItemUse = it }
            choice("Criticals", settings.criticals, listOf("Smart", "Ignore", "Always")) { settings.criticals = it }
            SocialText("Weapons", color = theme.textColorSecondary, fontSize = 12.sp)
            TriggerBotSettings.WEAPONS.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { weapon -> Chip(weapon, selected = weapon in settings.weapons) {
                        change {
                            val updated = if (weapon in settings.weapons) settings.weapons - weapon else settings.weapons + weapon
                            if (updated.isNotEmpty()) settings.weapons = updated
                        }
                    } }
                }
            }
            number("Delay after item use (ticks)", settings.delayPostStopUse, 0.0, 20.0) { settings.delayPostStopUse = it.toInt() }
            Chip("Save settings", selected = false) {
                status = runCatching { if (TriggerBotOptions.save(settings)) "Saved" else "Admin confirmation required" }
                    .getOrElse { "Check minimum and maximum values" }
            }
            if (status.isNotEmpty()) SocialText(status, color = theme.textColorSecondary, fontSize = 12.sp)
        }
    }
}

@Composable
internal fun AdminTargetSettingsCard() {
    val theme = OneConfigTheme.current
    val settings = remember { AdminTargets.options.draft() }
    var selected by remember { mutableStateOf(settings.combat) }
    Column(Modifier.fillMaxWidth().background(theme.componentBackground, ppShape(8.dp))
        .border(1.dp, theme.borderColor, ppShape(8.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SocialText("Combat targets", color = theme.textColor, fontSize = 17.sp)
        TargetSettings.CHOICES.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { target -> Chip(target, selected = target in selected) {
                    if (AdminFeatures.enabled()) {
                        settings.combat = if (target in selected) selected - target else selected + target
                        if (AdminTargets.options.save(settings)) selected = settings.combat
                    }
                } }
            }
        }
    }
}
