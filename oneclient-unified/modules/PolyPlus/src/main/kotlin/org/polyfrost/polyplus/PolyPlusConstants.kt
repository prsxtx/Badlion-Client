package org.polyfrost.polyplus

import org.oneclient.unified.runtime.UnifiedPlatform


object PolyPlusConstants {
    const val ID = "polyplus"
    const val NAME = "PolyPlus"
    const val DISPLAY_NAME = "Badlion Client"

    val IS_DEV_ENV: Boolean = UnifiedPlatform.loader().isDevelopmentEnvironment

    val VERSION: String = UnifiedPlatform.loader()
        .getModContainer(ID)
        .map { it.metadata.version.friendlyString }
        .orElse("unknown")

    val MINECRAFT_VERSION: String = UnifiedPlatform.loader()
        .getModContainer("minecraft")
        .map { it.metadata.version.friendlyString }
        .orElse("unknown")

    //? if ornithe {
    /*const val LOADER = "ornithe"
    *///?} else {
    const val LOADER = "fabric"
    //?}

    const val DISCORD_URL = "https://polyfrost.org/discord"
}
