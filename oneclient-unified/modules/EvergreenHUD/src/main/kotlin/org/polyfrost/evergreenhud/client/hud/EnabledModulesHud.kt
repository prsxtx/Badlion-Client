package org.polyfrost.evergreenhud.client.hud

import org.polyfrost.evergreenhud.client.utils.CachedTextHud
import org.polyfrost.oneconfig.api.config.v1.ConfigManager
import org.polyfrost.oneconfig.api.config.v1.Property
import org.polyfrost.oneconfig.api.config.v1.Tree
import org.polyfrost.oneconfig.api.config.v1.annotations.Slider
import org.polyfrost.oneconfig.api.config.v1.annotations.Switch
import org.polyfrost.oneconfig.api.ui.v1.ModToggles
import org.polyfrost.oneconfig.api.ui.v1.keybind.OneConfigKeybind
import org.polyfrost.oneconfig.internal.ui.api.findMasterSwitch
import org.polyfrost.oneconfig.internal.ui.components.asRenderText
import kotlin.time.Duration.Companion.milliseconds

/** Read-only view of the existing menu switches/binds, rather than a second module registry. */
class EnabledModulesHud : CachedTextHud("Enabled Modules", Category.INFO, prefix = "") {
    @Switch(title = "Show Keybinds") var showKeybinds = true
    @Slider(title = "Maximum Rows", min = 1f, max = 50f, step = 1f) var maximumRows = 20

    override fun getText(): String {
        if (!isReal) return "Zoom [C]\nFullbright [G]\nWaypoints"
        return ModuleReadout.entries().filter { it.enabled == true }.take(maximumRows.coerceIn(1, 50))
            .joinToString("\n") { row -> row.title + if (showKeybinds && row.binds.isNotEmpty()) " [${row.binds.joinToString(", ") { it.second }}]" else "" }
    }
    override fun shouldShow(): Boolean = !isReal || getText().isNotEmpty()
    override fun updateFrequency(): Long = 500.milliseconds.inWholeNanoseconds
}

class KeybindListHud : CachedTextHud("Keybind List", Category.INFO, prefix = "") {
    @Switch(title = "Include Disabled Modules") var includeDisabled = false
    @Slider(title = "Maximum Rows", min = 1f, max = 50f, step = 1f) var maximumRows = 20

    override fun getText(): String {
        if (!isReal) return "Zoom: C\nEmote Wheel: B"
        return ModuleReadout.entries().asSequence().filter { includeDisabled || it.enabled != false }
            .flatMap { row -> row.binds.asSequence().map { (name, keys) -> "${row.title} · $name: $keys" } }
            .take(maximumRows.coerceIn(1, 50)).joinToString("\n")
    }
    override fun shouldShow(): Boolean = !isReal || getText().isNotEmpty()
    override fun updateFrequency(): Long = 500.milliseconds.inWholeNanoseconds
}

private object ModuleReadout {
    data class Entry(val title: String, val enabled: Boolean?, val binds: List<Pair<String, String>>)
    private var next = 0L
    private var cached = emptyList<Entry>()
    fun entries(): List<Entry> {
        if (System.nanoTime() < next) return cached
        next = System.nanoTime() + 250_000_000L
        cached = ConfigManager.active().trees().mapNotNull { tree ->
            val title = tree.title?.asRenderText()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val enabled = ModToggles.toggleFor(tree.id.orEmpty())?.isEnabled() ?: tree.findMasterSwitch()?.get()
            val binds = ArrayList<Pair<String, String>>()
            fun visit(branch: Tree, depth: Int) {
                if (depth > 16 || binds.size >= 100) return
                for (node in branch.map.values) when (node) {
                    is Tree -> visit(node, depth + 1)
                    is Property<*> -> (node.get() as? OneConfigKeybind)?.takeIf { it.isBound }?.let {
                        binds.add((node.title?.asRenderText() ?: it.name ?: "Keybind") to it.displayName())
                    }
                }
            }
            visit(tree, 0)
            if (enabled == null && binds.isEmpty()) null else Entry(title, enabled, binds.distinct())
        }.sortedBy { it.title.lowercase() }
        return cached
    }
}
