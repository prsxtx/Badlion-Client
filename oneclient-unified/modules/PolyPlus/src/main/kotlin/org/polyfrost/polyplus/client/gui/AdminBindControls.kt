@file:OptIn(org.polyfrost.oneconfig.api.ui.v1.ExperimentalOneConfigUiApi::class)
package org.polyfrost.polyplus.client.gui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.polyfrost.oneconfig.api.ui.v1.components.Chip
import org.polyfrost.oneconfig.api.ui.v1.theme.OneConfigTheme
import org.polyfrost.polyplus.client.admin.input.AdminBindings

@Composable
internal fun AdminBindControls(name: String) {
    val theme = OneConfigTheme.current
    val module = AdminBindings.modules.first { it.name == name }
    DisposableEffect(name) { onDispose { AdminBindings.cancelRecord(name) } }
    @Suppress("UNUSED_VARIABLE") val revision = AdminBindings.revision
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SocialText("Bind", color = theme.textColorSecondary, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(if (AdminBindings.recording == name) "Press a key or mouse button…" else module.binding().displayName(), selected = AdminBindings.recording == name) {
                    AdminBindings.record(name)
                }
                Chip("Clear", selected = false) { AdminBindings.unbind(name) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            module.actions.forEach { action -> Chip(action, selected = module.action() == action) { AdminBindings.setAction(name, action) } }
        }
        if (AdminBindings.recording == name) SocialText("Esc cancels · Backspace clears", color = theme.textColorSecondary, fontSize = 11.sp)
    }
}
