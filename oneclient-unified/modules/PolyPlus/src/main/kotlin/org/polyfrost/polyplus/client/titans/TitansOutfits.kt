package org.polyfrost.polyplus.client.titans

import org.badlion.titans.cosmetics.LookLibrary
import org.polyfrost.oneconfig.api.notifications.v1.Notifications
import org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig as Options

object TitansOutfits {
    fun cycle() {
        TitansService.selection() // Bind the current UUID before reading its saved outfit library.
        val entries = runCatching { LookLibrary(Options.titansOutfits).outfits() }.getOrNull().orEmpty()
        if (entries.isEmpty()) { Notifications.info("Outfits", "Save a look in Cosmetics → Outfits first."); return }
        val index = entries.indexOfFirst { it.id() == Options.titansActiveOutfit }
        val outfit = entries[(index + 1) % entries.size]
        Options.titansActiveOutfit = outfit.id()
        TitansService.equip(outfit.look())
        Notifications.info("Outfit equipped", outfit.name())
    }
}
