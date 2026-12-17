package org.polyfrost.polyplus.client.admin

import org.badlion.client.AdminFeatures

/** Cached optional module access keeps PolyPlus independent of version-specific PolySprint classes. */
object AdminMovementModules {
    class Module(val name: String, simpleName: String, val options: List<String>) {
        private val type = runCatching { Class.forName("org.polyfrost.polysprint.client.$simpleName") }.getOrNull()
        private val instance = type?.getField("INSTANCE")?.get(null)
        private val getters = (options + "enabled").associateWith { key ->
            type?.getMethod("get" + key.replaceFirstChar(Char::uppercase))
        }
        private val setters = (options + "enabled").associateWith { key ->
            type?.getMethod("set" + key.replaceFirstChar(Char::uppercase), Boolean::class.javaPrimitiveType)
        }
        private val save = type?.getMethod("save")
        val available get() = type != null
        fun read(key: String): Boolean = getters[key]?.invoke(instance) == true
        fun write(key: String, value: Boolean) {
            if (!AdminFeatures.enabled() || key !in setters) return
            setters[key]?.invoke(instance, value)
            save?.invoke(instance)
        }
        fun reset() { setters["enabled"]?.invoke(instance, false) }
    }
    val eagle = Module("Eagle", "EagleConfig", listOf("blockCheck", "sneakPress", "lookDown"))
    val keepSprint = Module("KeepSprint", "KeepSprintConfig", listOf("fakeFov", "preserveHitReduction"))
    val noJumpDelay = Module("No Jump Delay", "NoJumpDelayConfig", emptyList())
    val modules = listOf(eagle, keepSprint, noJumpDelay).filter { it.available }
    fun reset() = modules.forEach { it.reset() }
}
