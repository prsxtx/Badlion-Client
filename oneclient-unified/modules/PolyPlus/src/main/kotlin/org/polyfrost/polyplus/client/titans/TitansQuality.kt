package org.polyfrost.polyplus.client.titans

import net.minecraft.client.Minecraft
import org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig as Options
import org.polyfrost.polyplus.client.gui.preview.PlayerPreviewRenderer
import org.polyfrost.polyplus.client.utils.ClientPlatform
import java.util.UUID
import org.badlion.titans.cosmetics.RenderLoad

/** Cosmetic-only nearest-player budget. Does not alter entities, packets, movement or nameplates. */
object TitansQuality {
    private var next = 0L
    private var visible = emptySet<UUID>()
    private var nearby = emptySet<UUID>()
    private var count = 0
    private var distances = emptyMap<UUID, Double>()
    private var world: Any? = null
    private var lastFrame = 0L
    private var nextPrune = 0L
    private val load = RenderLoad()
    private val windows = System.getProperty("os.name", "").startsWith("Windows", ignoreCase = true)
    private var thirdPerson = false
    fun inputCatchUp(): Boolean = load.pressured() && windows
    fun frame() {
        org.polyfrost.polyplus.client.features.ControllerInput.frame()
        val now = System.nanoTime()
        val mc = Minecraft.getInstance()
        //? if > 1.8.9 {
        thirdPerson = !mc.options.cameraType.isFirstPerson
        //?} else {
        /*thirdPerson = mc.options.perspective != 0
        *///?}
        if (lastFrame != 0L) {
            if (mc.player != null) load.sample(now - lastFrame, now)
            org.polyfrost.polyplus.client.features.ClientPerformance.frame(now - lastFrame, thirdPerson, now, mc.player != null)
        }
        lastFrame = now
        TitansCapes.flushUploads()
    }
    fun tick() {
        val now = System.nanoTime()
        if (now < next) return
        next = now + 250_000_000L
        org.polyfrost.polyplus.client.features.ClientFocus.tick()
        org.polyfrost.polyplus.client.features.ClientJournal.tick()
        org.polyfrost.polyplus.client.features.Waypoints.tick()
        org.polyfrost.polyplus.client.features.ServerProfiles.tick()
        val mc = Minecraft.getInstance()
        if (now >= nextPrune) {
            nextPrune = now + 5_000_000_000L
            org.badlion.titans.cosmetics.AsyncRenderCache.pruneIdle(now, 15_000_000_000L)
        }
        //? if > 1.8.9
        val level = mc.level
        //? if = 1.8.9
        //val level = mc.world
        if (world !== level) {
            TitansRenderResources.clear()
            world = level; load.reset(); lastFrame = 0L
        }
        val local = mc.player
        if (local == null) { visible = emptySet(); nearby = emptySet(); distances = emptyMap(); count = 0; return }
        //? if > 1.8.9
        val players = mc.level?.players().orEmpty()
        //? if = 1.8.9
        //val players = mc.world?.players.orEmpty()
        val radius = if (Options.titansQuality == 2) 24.0 else if (Options.titansQuality == 1) 64.0 else 48.0
        val budget = Options.titansMaxPlayers.coerceIn(4, 64).let { if (Options.titansQuality == 2) minOf(it, 12) else it }
        distances = players.asSequence().filter { it !== local && !it.isInvisible && !it.isSpectator }
            .map { player -> player.uuid to ((player.x - local.x).let { it * it } + (player.y - local.y).let { it * it } + (player.z - local.z).let { it * it }) }
            .filter { it.second <= radius * radius }.sortedBy { it.second }.take(128).toMap()
        nearby = distances.keys
        val wallTime = System.currentTimeMillis()
        visible = nearby.asSequence().filter { TitansService.hasRemoteAppearance(it, wallTime) }.take(budget).toSet()
        count = visible.size
        TitansCapes.trimIdle(now)
    }
    fun visible(owner: UUID): Boolean = owner in visible
    fun priority(owner: UUID?): Int = if (PlayerPreviewRenderer.isRenderingPreview() || owner != null && ClientPlatform.isLocalPlayerUuid(owner)) 0 else detail(owner) + 1
    fun nearbyPlayers(): Set<UUID> = nearby
    private fun localThirdPerson(owner: UUID?): Boolean = thirdPerson && owner != null &&
        !PlayerPreviewRenderer.isRenderingPreview() && ClientPlatform.isLocalPlayerUuid(owner)

    fun compactCape(owner: UUID): Boolean = !PlayerPreviewRenderer.isRenderingPreview() &&
        (detail(owner) > 0 || Options.titansQuality != 1 && localThirdPerson(owner))

    fun detail(owner: UUID?): Int {
        if (owner == null || PlayerPreviewRenderer.isRenderingPreview() || ClientPlatform.isLocalPlayerUuid(owner)) return 0
        val distance = distances[owner] ?: return 2
        return when { distance <= 16.0 * 16.0 -> 0; distance <= 32.0 * 32.0 && !load.pressured() -> 1; else -> 2 }
    }
    fun animationFps(owner: UUID?): Int {
        val fps = animationFps()
        if (Options.titansQuality != 1 && localThirdPerson(owner)) {
            return minOf(fps, if (load.pressured()) 6 else 10)
        }
        return when (detail(owner)) { 0 -> fps; 1 -> minOf(10, fps); else -> 5 }
    }

    fun localCapeFps(owner: UUID): Int {
        val configured = Options.titansCapeFps.coerceIn(1, 60)
        if (Options.titansQuality == 1 || !localThirdPerson(owner)) return configured
        return minOf(configured, if (load.pressured()) 5 else 10)
    }
    fun capeFps(owner: UUID): Int = when (detail(owner)) { 0 -> capeFps(); 1 -> 5; else -> 3 }
    fun secondaryEffects(owner: UUID): Boolean = detail(owner) < 2 && org.polyfrost.polyplus.client.features.ClientPolicies.allowed("cosmeticEffects")
    fun animationFps(): Int = when {
        PlayerPreviewRenderer.isRenderingPreview() -> 30
        Options.titansQuality == 1 -> 20
        Options.titansQuality == 2 || count > 16 -> 8
        else -> 15
    }
    fun capeFps(): Int = if (Options.titansQuality == 2 || Options.titansQuality == 0 && count > 16) 5 else 10
}
