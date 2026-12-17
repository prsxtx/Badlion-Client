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
import org.polyfrost.polyplus.client.admin.AdminBacktrack
import org.polyfrost.polyplus.client.admin.BacktrackOptions

@Composable internal fun BacktrackSettingsCard() {
    val theme=OneConfigTheme.current
    val settings=remember {BacktrackOptions.draft()}
    var expanded by remember {mutableStateOf(false)}
    var enabled by remember {mutableStateOf(AdminBacktrack.enabled)}
    var revision by remember {mutableIntStateOf(0)}
    var status by remember {mutableStateOf("")}
    @Suppress("UNUSED_VARIABLE") val observed=revision
    val form=AdminOptionForm(settings) {revision++;status="Unsaved changes"}
    LaunchedEffect(Unit) {while(true){enabled=AdminBacktrack.enabled;delay(100)}}
    Column(Modifier.fillMaxWidth().background(theme.componentBackground,ppShape(8.dp))
        .border(1.dp,theme.borderColor,ppShape(8.dp)).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            SocialText("Backtrack",color=theme.textColor,fontSize=17.sp)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Chip(if(enabled)"Enabled" else "Disabled",selected=enabled) {
                    if(AdminFeatures.enabled()){AdminBacktrack.setEnabled(!enabled);enabled=AdminBacktrack.enabled}
                }
                Chip("Settings",selected=expanded){expanded=!expanded}
            }
        }
        SocialText("Delay incoming updates while tracking a target.",color=theme.textColorSecondary,fontSize=12.sp)
        AdminBindControls("Backtrack")
        if(expanded) {
            form.number("Range min","rangeMin",0.0,10.0);form.number("Range max","rangeMax",0.0,10.0)
            form.number("Delay min (ms)","delayMin",0.0,1000.0);form.number("Delay max (ms)","delayMax",0.0,1000.0)
            form.number("Next backtrack delay min (ms)","nextDelayMin",0.0,2000.0)
            form.number("Next backtrack delay max (ms)","nextDelayMax",0.0,2000.0)
            form.number("Tracking buffer (ms)","trackingBuffer",0.0,2000.0)
            form.number("Chance (%)","chance",0.0,100.0)
            form.multi("Requirements","requires",listOf("Click","MouseMovement","Weapon","EmptyHand","VanillaName","NotBreaking"))
            form.toggle("Pause on hurt time","pauseOnHurtTime")
            if(settings.pauseOnHurtTime)form.number("Hurt time","hurtTime",0.0,10.0)
            form.choice("Target mode","targetMode",listOf("Attack","Range"))
            form.number("Last attack time to work (ms)","lastAttackTimeToWork",0.0,5000.0)
            form.choice("ESP","esp",listOf("Box","Model","Wireframe","None"))
            when(settings.esp) {
                "Box"->{form.text("Box color (#AARRGGBB)","boxColor",9);form.text("Outline color (#AARRGGBB)","boxOutline",9)}
                "Model"->{form.text("Outline color (#AARRGGBB)","modelOutline",9);form.number("Light (%)","modelLightPercent",0.0,100.0)}
                "Wireframe"->{form.text("Wireframe color (#AARRGGBB)","wireColor",9);form.text("Outline color (#AARRGGBB)","wireOutline",9)}
            }
            Chip("Save settings",selected=false) {
                status=runCatching {if(BacktrackOptions.save(settings))"Saved" else "Admin confirmation required"}
                    .getOrElse {"Check minimum/maximum ranges and color values"}
            }
            if(status.isNotEmpty())SocialText(status,color=theme.textColorSecondary,fontSize=12.sp)
        }
    }
}
