package org.polyfrost.evergreenhud.client.utils.shaders

import org.oneclient.unified.runtime.UnifiedPlatform


sealed interface ShaderMod {
    val modIds: List<String>

    val displayName: String

    val isPresent: Boolean
        get() = modIds.any { UnifiedPlatform.loader().isModLoaded(it) }

    fun shadersEnabled(): Boolean

    fun packName(): String?

    companion object {
        private val ALL: List<ShaderMod> = listOf(IrisShaderMod)

        val active: ShaderMod? by lazy { ALL.firstOrNull(ShaderMod::isPresent) }

        fun isSupported(): Boolean = active != null
    }
}
