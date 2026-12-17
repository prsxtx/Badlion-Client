@file:OptIn(org.polyfrost.oneconfig.api.ui.v1.ExperimentalOneConfigUiApi::class)
package org.polyfrost.polyplus.client.gui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.badlion.client.performance.FrameWindow
import org.polyfrost.oneconfig.api.ui.v1.theme.OneConfigTheme
import org.polyfrost.oneconfig.utils.v1.ClipboardHelper
import org.polyfrost.polyplus.client.features.ClientPerformance
import org.polyfrost.polyplus.client.gui.wardrobe.TitansButton
import java.util.Locale

@Composable
internal fun PerformanceScreen() {
    var scene by remember { mutableStateOf(false) }
    if (scene) { BenchmarkScene { scene = false }; return }
    var revision by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { while (true) { delay(500); revision++ } }
    val first = remember(revision) { ClientPerformance.first() }
    val third = remember(revision) { ClientPerformance.third() }
    val benchmark = remember(revision) { ClientPerformance.benchmark() }
    val system = remember(revision) { ClientPerformance.systemMetrics() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SocialText("Performance", fontSize = 22.sp)
        SocialText("Frame times measured locally while a world is open. F5 has a separate history.", fontSize = 12.sp)
        SocialText("Heap: ${system.heapMiB} / ${system.maxHeapMiB} MiB · Process CPU: ${system.processCpuPercent?.let { String.format(Locale.ROOT, "%.1f%%", it) } ?: "unavailable"}", fontSize = 12.sp)
        SocialText("Native GPU frame timing: ${system.gpuFramePercent?.let { String.format(Locale.ROOT, "%.1f%%", it) } ?: "unavailable (native timer inactive or unsupported)"}. This is frame time relative to CPU time, not total GPU device load.", fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TitansButton("Performance overlay", org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig.performanceHud) {
                org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig.performanceHud = !org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig.performanceHud
                org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig.save(); revision++
            }
            TitansButton("Fixed preview benchmark") { scene = true }
        }
        FrameSummary("First person", first)
        FrameSummary("F5 / third person", third)
        SocialText("60-second comparison", fontSize = 16.sp)
        SocialText("Use the same world, camera path, resolution and player count for each run. Menus are included while a world is open.", fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TitansButton(if (ClientPerformance.benchmarking()) "Restart recording" else "Start recording") { ClientPerformance.startBenchmark(); revision++ }
            TitansButton("Stop") { ClientPerformance.stopBenchmark(); revision++ }
            TitansButton("Copy measurements") {
                val json = com.google.gson.JsonObject().apply {
                    addProperty("format", 1); addProperty("measuredAt", java.time.Instant.now().toString())
                    addProperty("scope", "local-client-frame-times")
                    addProperty("benchmarkScenario", ClientPerformance.benchmarkScenario)
                    addProperty("benchmarkLook", ClientPerformance.benchmarkLook)
                    add("firstPerson", com.google.gson.Gson().toJsonTree(first))
                    add("thirdPerson", com.google.gson.Gson().toJsonTree(third))
                    add("benchmark", com.google.gson.Gson().toJsonTree(benchmark))
                }
                status = if (ClipboardHelper.setString(json.toString())) "Measurements copied" else "Clipboard unavailable"
            }
        }
        if (ClientPerformance.hasBenchmark()) FrameSummary(if (ClientPerformance.benchmarking()) "Recording…" else "Last recording", benchmark)
        SocialText(status, fontSize = 12.sp)
    }
}

@Composable
private fun FrameSummary(title: String, data: FrameWindow.Snapshot) {
    val color = OneConfigTheme.accent
    val graph = remember(data) {
        val raw = data.timelineMillis()
        if (raw.size <= 512) raw else DoubleArray(512) { bucket ->
            var peak = 0.0
            for (index in bucket * raw.size / 512 until (bucket + 1) * raw.size / 512) peak = maxOf(peak, raw[index])
            peak
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        SocialText(title, fontSize = 15.sp)
        SocialText(if (data.samples() == 0) "No samples yet" else String.format(Locale.ROOT,
            "%.0f FPS · median %.2f ms · p95 %.2f ms · p99 %.2f ms · max %.2f ms", data.fps(), data.medianMillis(), data.p95Millis(), data.p99Millis(), data.maxMillis()), fontSize = 12.sp)
        SocialText("${data.frames()} frames · ${data.slowFrames()} frames above 50 ms · ${String.format(Locale.ROOT, "%.1f", data.seconds())} s sampled", fontSize = 11.sp)
        Canvas(Modifier.fillMaxWidth().height(64.dp)) {
            val values = graph
            val ceiling = maxOf(50.0, data.p99Millis())
            for (i in 1 until values.size) {
                fun point(index: Int) = Offset(index.toFloat() / (values.size - 1) * size.width,
                    size.height * (1f - (values[index] / ceiling).coerceIn(0.0, 1.0).toFloat()))
                drawLine(color, point(i - 1), point(i), strokeWidth = 1f)
            }
        }
    }
}
