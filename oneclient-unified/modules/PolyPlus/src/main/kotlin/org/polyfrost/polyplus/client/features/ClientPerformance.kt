package org.polyfrost.polyplus.client.features

import org.badlion.client.performance.FrameWindow
import net.minecraft.client.Minecraft
import java.lang.management.ManagementFactory
import java.util.Locale

/** Sampling is local and bounded. The UI requests expensive summaries at most twice a second. */
object ClientPerformance {
    private val firstPerson = FrameWindow(1200)
    private val thirdPerson = FrameWindow(1200)
    private val benchmark = FrameWindow(60_000)
    private var benchmarkUntil = 0L
    private var benchmarkStarted = false
    var sceneBenchmark = false; private set
    var benchmarkScenario = "manual-world-recording"; private set
    var benchmarkLook = ""; private set
    private var nextHud = 0L
    private var lines = emptyList<String>()
    data class SystemMetrics(val heapMiB: Long, val maxHeapMiB: Long, val processCpuPercent: Double?, val gpuFramePercent: Double?)
    fun systemMetrics(): SystemMetrics {
        val memory = ManagementFactory.getMemoryMXBean().heapMemoryUsage
        val cpu = (ManagementFactory.getOperatingSystemMXBean() as? com.sun.management.OperatingSystemMXBean)?.processCpuLoad?.takeIf { it >= 0 }?.times(100)
        // Native frame timer result, not total device utilization. Zero also means the timer is inactive.
        //? if >1.8.9 {
        val gpu = Minecraft.getInstance().gpuUtilization.takeIf { it.isFinite() && it > 0 }
        //?} else {
        /*val gpu: Double? = null
        *///?}
        return SystemMetrics(memory.used / 1048576, memory.max / 1048576, cpu, gpu)
    }
    fun hudLines(third: Boolean): List<String> {
        val now = System.nanoTime()
        if (now < nextHud) return lines
        nextHud = now + 500_000_000L
        val data = if (third) this.third() else first()
        val system = systemMetrics()
        fun percent(value: Double?) = value?.let { String.format(Locale.ROOT, "%.0f%%", it) } ?: "n/a"
        lines = listOf(String.format(Locale.ROOT, "%s  %.0f FPS · p95 %.1f ms · p99 %.1f ms", if (third) "F5" else "FPS", data.fps(), data.p95Millis(), data.p99Millis()),
            "CPU ${percent(system.processCpuPercent)} · GPU frame ${percent(system.gpuFramePercent)} · Heap ${system.heapMiB}/${system.maxHeapMiB} MiB")
        return lines
    }
    fun frame(nanos: Long, third: Boolean, now: Long, inWorld: Boolean = true) {
        if (inWorld) (if (third) thirdPerson else firstPerson).sample(nanos)
        if (!ClientPolicies.allowed("performanceRecording")) benchmarkUntil = 0L
        if (benchmarkUntil != 0L && (inWorld || sceneBenchmark)) {
            if (now < benchmarkUntil) benchmark.sample(nanos) else benchmarkUntil = 0L
        }
    }
    fun first(): FrameWindow.Snapshot = firstPerson.snapshot()
    fun third(): FrameWindow.Snapshot = thirdPerson.snapshot()
    fun benchmark(): FrameWindow.Snapshot = benchmark.snapshot()
    fun startBenchmark(scene: Boolean = false, look: String = "") {
        if (!ClientPolicies.allowed("performanceRecording")) return
        benchmark.reset(); benchmarkStarted = true
        sceneBenchmark = scene; benchmarkScenario = if (scene) "cosmetic-studio-orbit-v1" else "manual-world-recording"; benchmarkLook = look
        benchmarkUntil = System.nanoTime() + 60_000_000_000L
    }
    fun stopBenchmark() { benchmarkUntil = 0L; sceneBenchmark = false }
    fun benchmarking(): Boolean = benchmarkUntil != 0L && System.nanoTime() < benchmarkUntil
    fun hasBenchmark(): Boolean = benchmarkStarted
}
