package org.polyfrost.polyplus.client.titans

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import org.badlion.titans.TitansApi
import org.badlion.titans.cosmetics.Selection
import org.badlion.titans.cosmetics.StaffCosmetics
import org.polyfrost.polyplus.client.PolyPlusClient
import org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig as Options
import org.polyfrost.polyplus.client.utils.ClientPlatform
import org.polyfrost.polyplus.privacy.PrivacyConsent
import java.util.UUID

/** Both viewer and wearer need current service authority; public badge ranks grant no access. */
object TitansStaffCosmetics {
    private data class Asset(val kind: String, val id: String, val preview: Boolean)
    private data class Look(val cape: String?, val shield: String?)
    private val queue = LinkedHashSet<Asset>()
    private val looks = HashMap<UUID, Look>()
    private var job: Job? = null
    private var epoch = 0L
    private var catalogUntil = 0L
    private var profilesUntil = 0L
    private var nextCatalog = 0L
    private var nextProfiles = 0L
    private var retry = 0L

    @JvmStatic fun allowed(): Boolean {
        if (!Options.titansEnabled || !PrivacyConsent.allowsOnlineServices()) return false
        val authority = TitansService.confirmed ?: return false
        return authority.fresh() && authority.uuid() == ClientPlatform.localPlayerUuid() &&
            authority.name().equals(ClientPlatform.localPlayerName(), true) &&
            authority.rank().canUseStaffCosmetics()
    }

    fun permits(owner: UUID, kind: String, id: String): Boolean {
        if (!StaffCosmetics.privateId(id)) return true
        val now = System.nanoTime()
        if (!allowed() || now >= catalogUntil || StaffCosmetics.get(kind, id) == null) return false
        if (ClientPlatform.isLocalPlayerUuid(owner)) return true
        val look = looks[owner] ?: return false
        return now < profilesUntil && (if (kind == "cape") look.cape else look.shield) == id
    }

    internal fun hasAppearance(owner: UUID): Boolean {
        val look = looks[owner] ?: return false
        return look.cape?.let { permits(owner, "cape", it) } == true ||
            look.shield?.let { permits(owner, "shield", it) } == true
    }

    fun visible(owner: UUID, input: Selection?): Selection? {
        var look = input
        if (!ClientPlatform.isLocalPlayerUuid(owner) && Options.titansShowOthers && TitansQuality.visible(owner) && allowed() && System.nanoTime() < profilesUntil) {
            looks[owner]?.let { restricted ->
                look = (look ?: Selection.empty()).let { base ->
                    var merged = base
                    restricted.cape?.let { merged = merged.withId("cape", it) }
                    restricted.shield?.let { merged = merged.withId("shield", it) }
                    merged
                }
            }
        }
        var clean = look ?: return null
        for (kind in listOf("cape", "shield")) clean.id(kind)?.let {
            if (!permits(owner, kind, it)) clean = clean.withId(kind, null)
        }
        return clean
    }

    @JvmStatic fun request(kind: String, id: String, preview: Boolean) {
        if (!allowed() || System.nanoTime() >= catalogUntil || StaffCosmetics.get(kind, id) == null) return
        if (preview && StaffCosmetics.preview(kind, id) != null || !preview && StaffCosmetics.image(kind, id) != null) return
        if (queue.size < 160) queue.add(Asset(kind, id, preview))
    }

    fun clear() {
        epoch++; job?.cancel(); job = null
        queue.clear(); looks.clear(); StaffCosmetics.clear()
        catalogUntil = 0; profilesUntil = 0; nextCatalog = 0; nextProfiles = 0; retry = 0
    }

    fun invalidate() {
        if (!allowed() && (catalogUntil != 0L || job != null)) {
            clear(); TitansCapes.clear()
        }
    }

    fun tick(api: TitansApi, roster: Collection<UUID>) {
        invalidate()
        if (!allowed() || job?.isActive == true || System.nanoTime() < retry) return
        val now = System.nanoTime()
        val readCatalog = now >= nextCatalog
        val readProfiles = now >= nextProfiles
        // The currently visible selection previews take precedence over background world textures.
        val batch = queue.sortedBy { if (it.preview) 0 else 1 }.take(4)
        if (!readCatalog && !readProfiles && batch.isEmpty()) return
        queue.removeAll(batch.toSet())
        val generation = epoch
        val players = roster.take(128)
        job = PolyPlusClient.SCOPE.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                if (readCatalog) {
                    val response = runInterruptible { api.staffCosmetics(body("catalog")) }
                    ClientPlatform.runOnMain {
                        if (epoch == generation && allowed()) {
                            StaffCosmetics.catalog(response)
                            catalogUntil = System.nanoTime() + 25_000_000_000L
                            nextCatalog = System.nanoTime() + 15_000_000_000L
                        }
                    }
                }
                if (readProfiles) {
                    val request = body("profiles")
                    request.add("uuids", JsonArray().also { ids -> players.forEach { ids.add(com.google.gson.JsonPrimitive(it.toString())) } })
                    val response = runInterruptible { api.staffCosmetics(request) }
                    val found = response.getAsJsonObject("profiles").entrySet().associate { (key, value) ->
                        val selection = value.asJsonObject
                        UUID.fromString(key) to Look(selection.get("cape")?.asString, selection.get("shield")?.asString)
                    }
                    ClientPlatform.runOnMain {
                        if (epoch == generation && allowed()) {
                            looks.clear(); looks.putAll(found)
                            profilesUntil = System.nanoTime() + 25_000_000_000L
                            nextProfiles = System.nanoTime() + 10_000_000_000L
                        }
                    }
                }
                for (asset in batch) {
                    val request = body("asset").also {
                        it.addProperty("kind", asset.kind); it.addProperty("id", asset.id)
                        it.addProperty("part", if (asset.preview) "preview" else "texture")
                    }
                    val response = runInterruptible { api.staffCosmetics(request) }
                    val image = StaffCosmetics.decode(asset.kind, response, asset.preview)
                    ClientPlatform.runOnMain {
                        if (epoch == generation && allowed() && System.nanoTime() < catalogUntil)
                            StaffCosmetics.image(asset.kind, asset.id, image, asset.preview)
                    }
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (error: Exception) {
                ClientPlatform.runOnMain {
                    if (epoch == generation) {
                        retry = System.nanoTime() + 5_000_000_000L
                        if (error is TitansApi.Failure && (error.status() == 401 || error.status() == 403)) {
                            clear(); TitansCapes.clear()
                            retry = System.nanoTime() + 5_000_000_000L
                        }
                    }
                }
            }
        }
    }

    private fun body(action: String) = JsonObject().also { it.addProperty("action", action) }
}
