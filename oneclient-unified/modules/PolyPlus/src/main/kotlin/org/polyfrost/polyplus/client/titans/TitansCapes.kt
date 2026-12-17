package org.polyfrost.polyplus.client.titans

import net.minecraft.resources.Identifier
import org.badlion.titans.cosmetics.Selection
import org.badlion.titans.geometry.CapeFrames
import org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig as Options
import org.polyfrost.polyplus.client.cosmetics.CachedCape
import org.polyfrost.polyplus.client.gui.preview.PlayerPreviewRenderer
import org.polyfrost.polyplus.client.gui.preview.PreviewTimeline
import org.polyfrost.polyplus.client.network.http.responses.BodySlot
import org.polyfrost.polyplus.client.utils.ClientPlatform
import java.util.UUID

/** Uploads/releases reuse PolyPlus' legacy/modern dynamic textures. */
object TitansCapes {
    private data class Key(val kind: String, val id: String, val rateGroup: Int, val color: Int, val studio: Boolean, val compact: Boolean)
    private data class Uploaded(val cape: CachedCape, var frame: String, var touched: Long)
    private data class Pending(val frame: CapeFrames.Frame, val touched: Long)
    private val pending = LinkedHashMap<Key, Pending>()
    private val frames = CapeFrames()
    private val started = System.nanoTime()
    private var lastRequest = started
    private var nextTexture = -1_000_000
    private val textures = object : LinkedHashMap<Key, Uploaded>(16, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, Uploaded>?): Boolean {
            if (size <= 32) return false
            eldest?.value?.cape?.release()
            return true
        }
    }

    @JvmStatic fun selected(owner: UUID): Boolean = TitansService.profile(owner)?.id("cape")?.let(CapeFrames::supported) == true

    fun rawTexture(owner: UUID): Identifier? {
        val look = TitansService.profile(owner) ?: return null
        return capeTexture(owner, look)
    }

    @JvmStatic fun resource(owner: UUID): Identifier? = resourceForLook(owner, TitansService.profile(owner))

    internal fun resourceForLook(owner: UUID, look: Selection?): Identifier? {
        if (!PlayerPreviewRenderer.isRenderingPreview() && !Options.isVisible(BodySlot.Cape, owner)) return null
        return capeTexture(owner, look ?: return null)
    }

    internal fun capeTexture(owner: UUID, look: Selection): Identifier? {
        val id = look.id("cape") ?: return null
        if (!TitansStaffCosmetics.permits(owner, "cape", id)) return null
        val local = ClientPlatform.isLocalPlayerUuid(owner)
        val fps = if (local) TitansQuality.localCapeFps(owner) else TitansQuality.capeFps(owner)
        return texture("cape", id, fps, look.styleNumber("capeColor", 0xFFFFFF), local)
    }

    fun shieldResource(owner: UUID): Identifier? {
        val look = TitansService.profile(owner) ?: return null
        return shieldTexture(owner, look)
    }

    internal fun shieldTexture(owner: UUID, look: Selection): Identifier? {
        val id = look.id("shield") ?: return null
        if (!TitansStaffCosmetics.permits(owner, "shield", id)) return null
        return texture("shield", id, TitansQuality.capeFps(owner), look.styleNumber("shieldColor", 0xFFFFFF))
    }

    private fun texture(kind: String, id: String, fps: Int, color: Int, local: Boolean = false): Identifier? {
        // Adin's studio has its own playback clock and texture. World players can share an animation.
        val preview = PlayerPreviewRenderer.isRenderingPreview()
        val studio = preview && PreviewTimeline.active
        val compact = kind == "cape" && !preview && Options.titansQuality != 1
        // Changes to the local animation rate reuse the registered texture and its last frame.
        val key = Key(kind, id, if (local) 0 else fps, color, studio, compact)
        if (org.badlion.titans.cosmetics.StaffCosmetics.privateId(id)) {
            if (!TitansStaffCosmetics.allowed()) return null
            TitansStaffCosmetics.request(key.kind, id, false)
        }
        val seconds = if (studio) PreviewTimeline.seconds() else (System.nanoTime() - started) / 1e9
        val now = System.nanoTime()
        lastRequest = now
        val uploaded = textures[key]
        uploaded?.touched = now
        // While decoding the next animation frame, keep displaying the uploaded one.
        // An arbitrary cache hit can be a future frame or a frame from the previous loop.
        val desired = if (kind != "shield") {
            frames.request(id, seconds, fps, color, compact) ?: if (uploaded == null) frames.latest(id, fps, color, compact) else null
        } else {
            frames.requestShield(id, seconds, fps, color) ?: if (uploaded == null) frames.latestShield(id, fps, color) else null
        }
        if (desired != null && uploaded?.frame != desired.key()) {
            pending[key] = Pending(desired, now)
            while (pending.size > 32) pending.remove(pending.keys.first())
        } else if (desired != null) {
            pending.remove(key)
        }
        if (kind != "shield") frames.request(id, seconds + 1.0 / fps, fps, color, compact)
        else frames.requestShield(id, seconds + 1.0 / fps, fps, color)
        return uploaded?.cape?.asTexture()
    }

    /** Coalesce frames and cap GPU uploads, rather than uploading once per visible player. */
    fun flushUploads() {
        val iterator = pending.entries.iterator()
        var count = 0
        var bytes = 0L
        while (iterator.hasNext() && count < 2) {
            val (key, request) = iterator.next()
            val size = request.frame.image().width.toLong() * request.frame.image().height * 4
            // A full-size cape is 2 MiB. Keep two large transfers off the same game frame.
            if (count > 0 && bytes + size > 3L * 1024 * 1024) break
            iterator.remove()
            if (System.nanoTime() - request.touched > 15_000_000_000L) continue
            val uploaded = textures[key]
            if (uploaded == null) {
                val cape = CachedCape(nextTexture--, request.frame.image(), 1)
                if (cape.asTexture() != null) textures[key] = Uploaded(cape, request.frame.key(), request.touched)
            } else if (uploaded.frame != request.frame.key() && uploaded.cape.replaceFrame(request.frame.image())) {
                uploaded.frame = request.frame.key()
            }
            count++; bytes += size
        }
    }

    fun trimIdle(now: Long) {
        val iterator = textures.entries.iterator()
        while (iterator.hasNext()) {
            val item = iterator.next()
            if (now - item.value.touched > 15_000_000_000L) { item.value.cape.release(); iterator.remove() }
        }
        if (textures.isEmpty() && pending.isEmpty() && frames.pending() == 0 && now - lastRequest > 15_000_000_000L) frames.clear()
    }
    fun clear() { pending.clear(); textures.values.forEach { it.cape.release() }; textures.clear(); frames.clear() }

    fun diagnostics(): String = "Cape frames: ${frames.cached()}/64 · pending ${frames.pending()}/16 · failed ${frames.broken().size}"
}
