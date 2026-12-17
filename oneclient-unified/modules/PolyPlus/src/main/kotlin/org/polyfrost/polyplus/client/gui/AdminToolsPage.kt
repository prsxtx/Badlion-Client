@file:OptIn(org.polyfrost.oneconfig.api.ui.v1.ExperimentalOneConfigUiApi::class)

package org.polyfrost.polyplus.client.gui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.badlion.client.AdminFeatures
import org.polyfrost.oneconfig.api.ui.v1.components.Chip
import org.polyfrost.oneconfig.api.ui.v1.page.OneConfigPage
import org.polyfrost.oneconfig.api.ui.v1.page.PageGroup
import org.polyfrost.oneconfig.api.ui.v1.page.PageText
import org.polyfrost.oneconfig.api.ui.v1.theme.OneConfigTheme
import org.polyfrost.polyplus.client.PolyPlusConfig
import org.polyfrost.polyplus.client.admin.AdminTools
import org.polyfrost.polyplus.client.admin.AdminFastBreak
import org.polyfrost.polyplus.client.gui.wardrobe.WardrobeTextField

/** Only functional ports are listed. Unported modules must not become inert switches. */
internal object AdminToolsPage : OneConfigPage(
    "polyplus:admin_tools", PageText.literal("Admin Tools"), "settings",
    PageGroup.MODS_AND_OPTIONS,
) {
    override val order get() = 400
    // Compose observes this main-thread state. A second, non-observable service read can
    // hide the entry during verification without ever invalidating that composition.
    // Navigation content and every action still check live authority below.
    override val showInSidebar get() = AdminTools.authorized

    @Composable
    override fun Content() {
        // The state handles live revocation; the direct check also protects direct navigation.
        if (!AdminTools.authorized || !AdminFeatures.enabled()) return
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(25.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SocialText("Admin Tools", fontSize = 22.sp, color = OneConfigTheme.current.textColor)
            AdminMovementSettingsCards()
            AdminExistingCombatSettingsCards()
            AutoToolSettingsCard()
            FastBreakSettings()
            TriggerBotSettingsCard()
            AimbotSettingsCard()
            BacktrackSettingsCard()
            TickBaseSettingsCard()
            TpAuraSettingsCard()
            ScaffoldSettingsCard()
            ChamsSettingsCard()
            EspSettingsCard()
            AdminTargetSettingsCard()
            AdminCombatExtrasCard()
        }
    }
}

@Composable
private fun FastBreakSettings() {
    val theme = OneConfigTheme.current
    var enabled by remember { mutableStateOf(AdminFastBreak.enabled) }
    var onlyTool by remember { mutableStateOf(PolyPlusConfig.adminFastBreakOnlyTool) }
    var mode by remember { mutableIntStateOf(PolyPlusConfig.adminFastBreakMode) }
    var damage by remember { mutableStateOf(PolyPlusConfig.adminFastBreakDamage.toString()) }
    LaunchedEffect(Unit) {
        while (true) { enabled = AdminFastBreak.enabled; delay(100) }
    }
    Column(Modifier.fillMaxWidth().background(theme.componentBackground, ppShape(8.dp))
        .border(1.dp, theme.borderColor, ppShape(8.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SocialText("FastBreak", fontSize = 17.sp, color = theme.textColor)
            Chip(if (enabled) "Enabled" else "Disabled", selected = enabled) {
                if (AdminFeatures.enabled()) { AdminFastBreak.setEnabled(!enabled); enabled = AdminFastBreak.enabled }
            }
        }
        SocialText("Break blocks faster.", fontSize = 12.sp, color = theme.textColorSecondary)
        AdminBindControls("FastBreak")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("None", "Grim-2.3.48").forEachIndexed { index, name ->
                Chip(name, selected = mode == index) {
                    if (AdminFeatures.enabled()) { mode = index; PolyPlusConfig.adminFastBreakMode = index; PolyPlusConfig.save() }
                }
            }
        }
        Chip("Only Tool", selected = onlyTool) {
            if (AdminFeatures.enabled()) { onlyTool = !onlyTool; PolyPlusConfig.adminFastBreakOnlyTool = onlyTool; PolyPlusConfig.save() }
        }
        SocialText("Break Damage (0.1–1.0)", fontSize = 12.sp, color = theme.textColorSecondary)
        WardrobeTextField(damage, { draft ->
            if (AdminFeatures.enabled()) {
                damage = draft
                draft.toFloatOrNull()?.takeIf { it.isFinite() && it in 0.1f..1f }?.let {
                    PolyPlusConfig.adminFastBreakDamage = it; PolyPlusConfig.save()
                }
            }
        }, "0.8", Modifier.width(160.dp), maxLength = 8)
    }
}
