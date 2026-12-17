package org.polyfrost.polyplus.client.titans

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import org.badlion.titans.cosmetics.CosmeticAccounts
import org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig as Options
import java.util.UUID

/** Main-thread preferences; account changes never inherit the outgoing player's look. */
internal object TitansCosmeticAccounts {
    private data class Preferences(val look: String, val outfits: String, val active: String,
        val favorites: List<String>, val linked: Boolean, val spray: String, val cameras: String) {
        fun json() = JsonObject().apply {
            addProperty("look", look); addProperty("outfits", outfits); addProperty("active", active)
            add("favorites", JsonArray().apply { favorites.forEach { add(com.google.gson.JsonPrimitive(it)) } })
            addProperty("linked", linked); addProperty("spray", spray); addProperty("cameras", cameras)
        }
    }
    private var bound: UUID? = null
    private var store: CosmeticAccounts? = null
    private var previous: Preferences? = null

    private fun capture() = Preferences(Options.titansLook, Options.titansOutfits,
        Options.titansActiveOutfit, Options.titansFavorites.toList(), Options.titansLinkedPalette,
        Options.titansSpray, Options.titansCameraPaths)

    fun bind(owner: UUID): Boolean {
        if (bound == owner && Options.titansCosmeticsOwner == owner.toString()) return false
        val accounts = runCatching { CosmeticAccounts(Options.titansAccountCosmetics) }.getOrElse {
            Options.titansAccountCosmeticsRecovery = Options.titansAccountCosmetics
            CosmeticAccounts("{}")
        }
        val savedOwner = runCatching { UUID.fromString(Options.titansCosmeticsOwner) }.getOrNull()
        // Existing flat preferences are claimed once, by the first actual Minecraft UUID.
        val saved = accounts.activate(owner, savedOwner, capture().json())
        fun text(key: String, fallback: String) = runCatching { saved.get(key)?.asString }.getOrNull() ?: fallback
        Options.titansLook = text("look", "{}")
        Options.titansOutfits = text("outfits", "[]")
        Options.titansActiveOutfit = text("active", "")
        Options.titansFavorites = runCatching { saved.getAsJsonArray("favorites")?.map { it.asString }?.take(2048)?.toTypedArray() }.getOrNull() ?: emptyArray()
        Options.titansLinkedPalette = runCatching { saved.get("linked")?.asBoolean }.getOrNull() ?: false
        Options.titansSpray = text("spray", "spray_0")
        Options.titansCameraPaths = text("cameras", "[[],[],[]]")
        Options.titansCosmeticsOwner = owner.toString()
        bound = owner; store = accounts; previous = null
        flush()
        return true
    }

    fun flush() {
        val owner = bound ?: return
        val current = capture()
        if (current == previous) return
        val accounts = store ?: return
        accounts.put(owner, current.json())
        Options.titansAccountCosmetics = accounts.toString()
        previous = current
        Options.save()
    }
}
