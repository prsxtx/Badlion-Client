package org.polyfrost.polyplus.client.titans

/** Called on the game thread; CPU jobs cannot publish into a cleared generation. */
internal object TitansRenderResources {
    fun clear() {
        TitansCapes.clear(); TitansProcedural.clear(); TitansPremium.clear()
        TitansShields.clear(); TitansCloth.clear(); TitansAttachments.clear(); TitansItems.clear()
    }
}
