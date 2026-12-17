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
import org.polyfrost.polyplus.client.admin.AdminAimbot
import org.polyfrost.polyplus.client.admin.AimbotOptions
import org.polyfrost.polyplus.client.admin.aiming.AimbotSettings
import org.polyfrost.polyplus.client.admin.combat.TargetSelectorOptions

@Composable internal fun AimbotSettingsCard() {
    val theme = OneConfigTheme.current
    val settings = remember { AimbotOptions.draft() }
    var expanded by remember { mutableStateOf(false) }
    var enabled by remember { mutableStateOf(AdminAimbot.enabled) }
    var revision by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("") }
    @Suppress("UNUSED_VARIABLE") val observed = revision
    val form = AdminOptionForm(settings) { revision++; status = "Unsaved changes" }
    LaunchedEffect(Unit) { while (true) { enabled = AdminAimbot.enabled; delay(100) } }
    Column(Modifier.fillMaxWidth().background(theme.componentBackground, ppShape(8.dp))
        .border(1.dp, theme.borderColor, ppShape(8.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SocialText("Aimbot", color = theme.textColor, fontSize = 17.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(if (enabled) "Enabled" else "Disabled", selected = enabled) {
                    if (AdminFeatures.enabled()) { AdminAimbot.setEnabled(!enabled); enabled = AdminAimbot.enabled }
                }
                Chip("Settings", selected = expanded) { expanded = !expanded }
            }
        }
        SocialText("Guide the camera toward a selected target.", color = theme.textColorSecondary, fontSize = 12.sp)
        AdminBindControls("Aimbot")
        if (expanded) {
            form.number("Range", "range", 1.0, 8.0)
            form.number("Wall range", "wallRange", 0.0, 8.0)
            form.number("Field of view", "target.fov", 0.0, 180.0)
            form.number("Maximum hurt time", "target.hurtTime", 0.0, 10.0)
            form.multi("Target priorities (first has precedence)", "target.priorities", TargetSelectorOptions.PRIORITIES, true)
            form.toggle("Lazy rotation", "lazyRotation")
            form.toggle("Crystals", "crystals")
            if (settings.crystals) {
                form.toggle("Crystals only", "crystalsOnly")
                form.toggle("Crystals only while using", "crystalsOnlyWhileUsing")
            }
            form.multi("Requirements", "requires", AimbotSettings.REQUIRES.toList())
            form.multi("Axis", "axis", listOf("Horizontal", "Vertical"))
            form.multi("Ignore", "ignore", listOf("Screen", "Container"))
            form.title("Aim point")
            form.multi("Exempt box parts", "aimPoint.exemptBoxParts", listOf("Head", "Body", "Feet"))
            form.toggle("Exempt best hit vector", "aimPoint.exemptBestHitVector")
            if (settings.aimPoint.exemptBestHitVector) {
                form.number("Vertical exemption", "aimPoint.exemptVertical", 0.0, 1.0)
                form.number("Horizontal exemption", "aimPoint.exemptHorizontal", 0.0, 1.0)
            }
            form.toggle("Gaussian", "aimPoint.gaussian")
            if (settings.aimPoint.gaussian) {
                for ((label, path, low, high) in listOf(
                    Spec("Yaw offset min", "yawOffsetMin", 0.0, 1.0), Spec("Yaw offset max", "yawOffsetMax", 0.0, 1.0),
                    Spec("Pitch offset min", "pitchOffsetMin", 0.0, 1.0), Spec("Pitch offset max", "pitchOffsetMax", 0.0, 1.0),
                    Spec("Chance (%)", "chance", 0.0, 100.0), Spec("Speed min", "speedMin", 0.01, 1.0),
                    Spec("Speed max", "speedMax", 0.01, 1.0), Spec("Tolerance", "tolerance", 0.01, 0.1)))
                    form.number(label, "aimPoint.$path", low, high)
                form.toggle("Dynamic", "aimPoint.dynamic")
                if (settings.aimPoint.dynamic) {
                    for ((label, path, low, high) in listOf(
                        Spec("Hurt time", "dynamicHurtTime", 0.0, 10.0), Spec("Yaw factor", "dynamicYawFactor", 0.0, 10.0),
                        Spec("Pitch factor", "dynamicPitchFactor", 0.0, 10.0), Spec("Dynamic speed min", "dynamicSpeedMin", 0.01, 1.0),
                        Spec("Dynamic speed max", "dynamicSpeedMax", 0.01, 1.0), Spec("Dynamic tolerance", "dynamicTolerance", 0.01, 0.1)))
                        form.number(label, "aimPoint.$path", low, high)
                }
            }
            form.toggle("Lazy aim point", "aimPoint.lazy")
            if (settings.aimPoint.lazy) {
                form.number("Threshold min", "aimPoint.thresholdMin", 0.01, 0.4)
                form.number("Threshold max", "aimPoint.thresholdMax", 0.01, 0.4)
            }
            form.toggle("Aim point delay", "aimPoint.delay")
            if (settings.aimPoint.delay) {
                form.number("Delay min (ticks)", "aimPoint.delayMin", 0.0, 5.0)
                form.number("Delay max (ticks)", "aimPoint.delayMax", 0.0, 5.0)
            }
            form.title("Angle smoothing")
            form.choice("Smoothing", "angleSmooth.mode", listOf("Interpolation", "Sigmoid", "Linear"))
            if (settings.angleSmooth.mode == "Interpolation") {
                for ((label, path) in listOf("Horizontal min (%)" to "horizontalPercentMin", "Horizontal max (%)" to "horizontalPercentMax",
                    "Vertical min (%)" to "verticalPercentMin", "Vertical max (%)" to "verticalPercentMax"))
                    form.number(label, "angleSmooth.$path", 1.0, 100.0)
                form.number("Direction change min (%)", "angleSmooth.directionChangeMin", 0.0, 100.0)
                form.number("Direction change max (%)", "angleSmooth.directionChangeMax", 0.0, 100.0)
                form.number("Midpoint", "angleSmooth.interpolationMidpoint", 0.0, 1.0)
            } else {
                val prefix = if (settings.angleSmooth.mode == "Linear") "linear" else "sigmoid"
                for ((label, suffix) in listOf("Horizontal min" to "HorizontalMin", "Horizontal max" to "HorizontalMax",
                    "Vertical min" to "VerticalMin", "Vertical max" to "VerticalMax")) form.number(label, "angleSmooth.$prefix$suffix", 0.0, 180.0)
                if (prefix == "sigmoid") {
                    form.number("Steepness", "angleSmooth.sigmoidSteepness", 0.0, 20.0)
                    form.number("Midpoint", "angleSmooth.sigmoidMidpoint", 0.0, 1.0)
                }
            }
            AdminTargetRenderingSettings(settings.targetRendering) { revision++; status = "Unsaved changes" }
            Chip("Save settings", selected = false) {
                status = runCatching { if (AimbotOptions.save(settings)) "Saved" else "Admin confirmation required" }
                    .getOrElse { "Check ranges and colors; wall range must not exceed range, inner radius must not exceed radius" }
            }
            if (status.isNotEmpty()) SocialText(status, color = theme.textColorSecondary, fontSize = 12.sp)
        }
    }
}
private data class Spec(val label: String, val path: String, val low: Double, val high: Double)
