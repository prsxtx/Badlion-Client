package org.polyfrost.crashpatch

import org.oneclient.unified.runtime.UnifiedPlatform


object CrashPatchConstants {

    // Placeholders replaced at build time from gradle.properties by the bloom DGT plugin
    const val ID = "@MOD_ID@"
    const val NAME = "@MOD_NAME@"
    const val VERSION = "@MOD_VERSION@"

    val gameDirectory by lazy { UnifiedPlatform.loader().gameDir }

    @JvmField
    var recoveredFromCrash = false

}