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
import org.polyfrost.oneconfig.api.config.v1.annotations.Dropdown
import org.polyfrost.oneconfig.api.config.v1.annotations.Slider
import org.polyfrost.oneconfig.api.config.v1.annotations.Switch
import org.polyfrost.oneconfig.api.ui.v1.components.Chip
import org.polyfrost.oneconfig.api.ui.v1.theme.OneConfigTheme
import org.polyfrost.polyplus.client.PolyPlusConfig
import org.polyfrost.polyplus.client.admin.AdminMovementModules
import org.polyfrost.polyplus.client.admin.input.AdminBindings
import org.polyfrost.polyplus.client.features.AdminCombatProfiles
import org.polyfrost.polyplus.client.gui.wardrobe.WardrobeTextField
import java.lang.reflect.Field

@Composable
private fun ExistingModuleCard(name: String, description: String, options: @Composable () -> Unit) {
    val theme = OneConfigTheme.current
    val module = AdminBindings.modules.first { it.name == name }
    var enabled by remember { mutableStateOf(module.enabled()) }
    var expanded by remember { mutableStateOf(false) }
    LaunchedEffect(name) { while (true) { enabled = module.enabled(); delay(100) } }
    Column(Modifier.fillMaxWidth().background(theme.componentBackground, ppShape(8.dp))
        .border(1.dp, theme.borderColor, ppShape(8.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SocialText(name, color = theme.textColor, fontSize = 17.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(if (enabled) "Enabled" else "Disabled", selected = enabled) {
                    if (AdminFeatures.enabled()) { module.enable(!module.enabled()); enabled = module.enabled() }
                }
                Chip("Settings", selected = expanded) { expanded = !expanded }
            }
        }
        SocialText(description, color = theme.textColorSecondary, fontSize = 12.sp)
        AdminBindControls(name)
        if (expanded) options()
    }
}

@Composable
internal fun AdminMovementSettingsCards() {
    val descriptions = mapOf(
        "No Jump Delay" to "Remove the delay between repeated ground jumps. Airborne jump rules stay unchanged.",
        "Eagle" to "Sneak automatically at a block edge.",
        "KeepSprint" to "Keep sprinting after attacks."
    )
    val labels = mapOf("blockCheck" to "Block Check", "sneakPress" to "Sneak Press (hold)",
        "lookDown" to "Look Down", "fakeFov" to "Fake FOV", "preserveHitReduction" to "Preserve Hit Reduction")
    val ordered = listOf(AdminMovementModules.noJumpDelay, AdminMovementModules.eagle, AdminMovementModules.keepSprint)
    for (module in ordered.filter { it.available }) {
        ExistingModuleCard(module.name, descriptions.getValue(module.name)) {
            for (option in module.options) {
                var value by remember { mutableStateOf(module.read(option)) }
                LaunchedEffect(module.name, option) { while (true) { value = module.read(option); delay(100) } }
                Chip(labels.getValue(option), selected = value) {
                    if (AdminFeatures.enabled()) { module.write(option, !module.read(option)); value = module.read(option) }
                }
            }
            if (module.name == "Eagle") SocialText("Sneak Press activates Eagle only while you hold the sneak key.",
                color = OneConfigTheme.current.textColorSecondary, fontSize = 12.sp)
        }
    }
}

// Reuse the original annotated fields: values, validation ranges and saved profiles
// stay shared with the existing gameplay hooks rather than creating parallel settings.
private val existingCombatFields = PolyPlusConfig::class.java.declaredFields.filter { field ->
    (field.name.startsWith("localReach") || field.name.startsWith("localVelocity")) &&
        field.name !in setOf("localReach", "localVelocity") && !field.name.contains("Key") &&
        (field.isAnnotationPresent(Switch::class.java) || field.isAnnotationPresent(Slider::class.java) || field.isAnnotationPresent(Dropdown::class.java))
}.onEach { it.isAccessible = true }

@Composable
private fun ExistingCombatOption(field: Field) {
    val theme = OneConfigTheme.current
    var revision by remember { mutableIntStateOf(0) }
    @Suppress("UNUSED_VARIABLE") val observed = revision
    LaunchedEffect(field) { while (true) { revision++; delay(100) } }
    fun write(value: Any) {
        if (AdminFeatures.enabled()) { field.set(PolyPlusConfig, value); PolyPlusConfig.save(); revision++ }
    }
    val toggle = field.getAnnotation(Switch::class.java)
    val slider = field.getAnnotation(Slider::class.java)
    val dropdown = field.getAnnotation(Dropdown::class.java)
    when {
        toggle != null -> Chip(toggle.title, selected = field.getBoolean(PolyPlusConfig)) { write(!field.getBoolean(PolyPlusConfig)) }
        dropdown != null -> {
            SocialText(dropdown.title, color = theme.textColorSecondary, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                dropdown.options.forEachIndexed { index, label -> Chip(label, selected = field.getInt(PolyPlusConfig) == index) { write(index) } }
            }
        }
        slider != null -> {
            var draft by remember { mutableStateOf(field.get(PolyPlusConfig).toString()) }
            val parsed = draft.toDoubleOrNull()
            val valid = parsed != null && parsed.isFinite() && parsed in slider.min.toDouble()..slider.max.toDouble() &&
                (field.type != Int::class.javaPrimitiveType || parsed == parsed.toInt().toDouble())
            SocialText("${slider.title} (${slider.min}–${slider.max})", color = theme.textColorSecondary, fontSize = 12.sp)
            WardrobeTextField(draft, { text ->
                if (AdminFeatures.enabled()) {
                    draft = text
                    text.toDoubleOrNull()?.takeIf { it.isFinite() && it in slider.min.toDouble()..slider.max.toDouble() }?.let { value ->
                        if (field.type == Int::class.javaPrimitiveType) { if (value == value.toInt().toDouble()) write(value.toInt()) }
                        else write(value.toFloat())
                    }
                }
            }, "${slider.min}–${slider.max}", Modifier.width(180.dp), maxLength = 12)
            if (!valid) SocialText("Enter a value within this range.", color = theme.textColorSecondary, fontSize = 11.sp)
        }
    }
}

@Composable
internal fun AdminExistingCombatSettingsCards() {
    ExistingModuleCard("Reach", "Extend melee targeting with the existing weapon, movement and target filters.") {
        existingCombatFields.filter { it.name.startsWith("localReach") }.forEach { ExistingCombatOption(it) }
    }
    ExistingModuleCard("No Hit Delay", "Remove the local click cooldown after a missed swing.") {}
    ExistingModuleCard("Velocity", "Adjust incoming knockback using the existing filters and explosion settings.") {
        existingCombatFields.filter { it.name.startsWith("localVelocity") }.forEach { ExistingCombatOption(it) }
    }
}

@Composable
internal fun AdminCombatExtrasCard() {
    val theme = OneConfigTheme.current
    var expanded by remember { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    @Suppress("UNUSED_VARIABLE") val observed = revision
    Column(Modifier.fillMaxWidth().background(theme.componentBackground, ppShape(8.dp))
        .border(1.dp, theme.borderColor, ppShape(8.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Chip("Combat HUD & Profiles", selected = expanded) { expanded = !expanded }
        if (expanded) {
            val toggles = listOf("Combat Status HUD" to "combatStatusHud", "Reach Distance HUD" to "combatDistanceHud", "Velocity Diagnostic HUD" to "combatVelocityDiagnostic")
            for ((label, name) in toggles) {
                val field = PolyPlusConfig::class.java.getDeclaredField(name).also { it.isAccessible = true }
                Chip(label, selected = field.getBoolean(PolyPlusConfig)) {
                    if (AdminFeatures.enabled()) { field.setBoolean(PolyPlusConfig, !field.getBoolean(PolyPlusConfig)); PolyPlusConfig.save(); revision++ }
                }
            }
            var name by remember { mutableStateOf(PolyPlusConfig.combatProfileName) }
            WardrobeTextField(name, { if (AdminFeatures.enabled()) { name = it; PolyPlusConfig.combatProfileName = it; PolyPlusConfig.save() } },
                "Profile name", Modifier.width(220.dp), maxLength = 48)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Save", selected = false) { AdminCombatProfiles.save() }
                Chip("Load", selected = false) { AdminCombatProfiles.load() }
                Chip("Next", selected = false) { AdminCombatProfiles.next() }
                Chip("Delete", selected = false) { AdminCombatProfiles.delete() }
                Chip("Show", selected = false) { AdminCombatProfiles.show() }
            }
        }
    }
}
