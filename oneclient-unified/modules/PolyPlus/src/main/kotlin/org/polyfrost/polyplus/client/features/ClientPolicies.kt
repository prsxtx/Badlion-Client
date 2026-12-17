package org.polyfrost.polyplus.client.features

import org.polyfrost.polyplus.client.titans.TitansService

/** Feature switches never grant staff rights or change the user's saved preferences. */
object ClientPolicies {
    fun allowed(feature: String): Boolean = TitansService.confirmed?.featureAllowed(feature) ?: true
}
