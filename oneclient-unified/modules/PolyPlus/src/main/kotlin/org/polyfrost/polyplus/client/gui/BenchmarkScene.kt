@file:OptIn(org.polyfrost.oneconfig.api.ui.v1.ExperimentalOneConfigUiApi::class)
package org.polyfrost.polyplus.client.gui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.badlion.titans.cosmetics.Selection
import org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig as Options
import org.polyfrost.polyplus.client.features.ClientPerformance
import org.polyfrost.polyplus.client.features.ClientPolicies
import org.polyfrost.polyplus.client.gui.preview.*
import org.polyfrost.polyplus.client.gui.wardrobe.TitansButton
import kotlin.math.sin

/** Fixed local avatar orbit; no player movement, camera packets or world changes. */
@Composable
internal fun BenchmarkScene(back: () -> Unit) {
    val look = remember { runCatching { Selection.parse(Options.titansLook) }.getOrElse { Selection.parse("{}") } }
    val avatar = remember { TitansStudioPose.Avatar(look) }
    val pose = remember { TitansStudioPose.Scene(TitansStudioPose.Motion.IDLE, 0) }
    val rotation = remember { PreviewRotation(0f) }
    var running by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Same outfit, game version, quality, resolution, and background world are required for comparisons.") }
    val previousTimeline = remember { Triple(PreviewTimeline.active, PreviewTimeline.clock.seconds(), PreviewTimeline.clock.playing()) }
    DisposableEffect(Unit) {
        PreviewTimeline.begin(); PreviewTimeline.clock.pause()
        onDispose {
            ClientPerformance.stopBenchmark()
            if (previousTimeline.first) {
                PreviewTimeline.clock.seek(previousTimeline.second)
                if (previousTimeline.third) PreviewTimeline.clock.resume() else PreviewTimeline.clock.pause()
            } else PreviewTimeline.end()
        }
    }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        try {
            status = "Warming preview assets for 5 seconds…"
            delay(5000)
            if (!ClientPolicies.allowed("performanceRecording")) { status = "Recording disabled by service policy"; return@LaunchedEffect }
            ClientPerformance.startBenchmark(true, look.json().toString())
            val start = System.nanoTime()
            while (ClientPerformance.benchmarking()) {
                val seconds = ((System.nanoTime() - start) / 1e9).coerceIn(0.0, 60.0)
                rotation.yaw = (seconds * 12.0).toFloat()
                rotation.pitch = (sin(seconds * Math.PI / 15) * 12).toFloat()
                PreviewTimeline.clock.seek(seconds)
                status = "Recording fixed orbit · ${seconds.toInt()} / 60 s"
                delay(16)
            }
            status = "Recording complete. Return to Performance to inspect or copy the measurements."
        } finally { ClientPerformance.stopBenchmark(); running = false }
    }
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SocialText("Cosmetic preview benchmark · orbit v1", fontSize = 18.sp)
        SocialText(status, fontSize = 12.sp)
        Box(Modifier.fillMaxWidth().weight(1f).background(Color(0xFF101923))) {
            PlayerPreview(Modifier.fillMaxSize(), previewKey = "badlion:benchmark-orbit-v1", autoSpin = false, allowDrag = false,
                live = true, modelScale = .42f, verticalAnchor = .62f, rotation = rotation, studioAvatar = avatar, studioScene = pose)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TitansButton(if (running) "Stop" else "Warm up & record") { running = !running }
            TitansButton("Back to measurements", onClick = back)
        }
    }
}
