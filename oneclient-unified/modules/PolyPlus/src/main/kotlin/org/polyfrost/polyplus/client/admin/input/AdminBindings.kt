@file:OptIn(org.polyfrost.oneconfig.api.ui.v1.ExperimentalOneConfigUiApi::class)
package org.polyfrost.polyplus.client.admin.input

import androidx.compose.runtime.*
import com.mojang.blaze3d.platform.InputConstants
import org.badlion.client.AdminFeatures
import org.polyfrost.oneconfig.api.event.v1.eventHandler
import org.polyfrost.oneconfig.api.event.v1.events.KeyInputEvent
import org.polyfrost.oneconfig.api.event.v1.events.MouseInputEvent
import org.polyfrost.oneconfig.api.event.v1.events.WindowFocusEvent
import org.polyfrost.oneconfig.api.platform.v1.Platform
import org.polyfrost.oneconfig.api.ui.v1.keybind.KeybindManager
import org.polyfrost.oneconfig.api.ui.v1.keybind.KeyModifiers
import org.polyfrost.oneconfig.api.ui.v1.keybind.OneConfigKeybind
import org.polyfrost.oneconfig.api.ui.v1.keybind.TextInputFocus
import org.polyfrost.polyplus.client.PolyPlusConfig
import org.polyfrost.polyplus.client.admin.AdminAutoTool
import org.polyfrost.polyplus.client.admin.AdminFastBreak
import org.polyfrost.polyplus.client.admin.AdminTriggerBot
import org.polyfrost.polyplus.client.admin.AdminAimbot
import org.polyfrost.polyplus.client.admin.AdminBacktrack
import org.polyfrost.polyplus.client.admin.AdminTickBase
import org.polyfrost.polyplus.client.admin.AdminScaffold
import org.polyfrost.polyplus.client.admin.AdminTpAura
import org.polyfrost.polyplus.client.admin.AdminChams
import org.polyfrost.polyplus.client.admin.AdminESP
import org.polyfrost.polyplus.client.admin.AdminMovementModules
import org.polyfrost.polyplus.client.features.LocalCombat
import org.polyfrost.polyplus.client.utils.ClientPlatform
import java.util.function.BooleanSupplier

/** Private bindings use the shared platform codec, including SDL/legacy version changes. */
object AdminBindings {
    data class Module(val name: String, val binding: () -> OneConfigKeybind, val action: () -> String,
        val writeBinding: (OneConfigKeybind) -> Unit, val writeAction: (String) -> Unit,
        val enabled: () -> Boolean, val enable: (Boolean) -> Unit, val state: ModuleBindState = ModuleBindState(),
        val activation: ((Boolean) -> Unit)? = null, val actions: List<String> = listOf("Toggle", "Hold", "Smart"))
    val modules = listOf(
        Module("Reach", { PolyPlusConfig.localReachKey }, { listOf("Always", "Hold", "Toggle").getOrElse(PolyPlusConfig.localReachKeyMode) { "Always" } },
            { PolyPlusConfig.localReachKey = it; PolyPlusConfig.refreshCombatKeybinds() },
            { PolyPlusConfig.localReachKeyMode = listOf("Always", "Hold", "Toggle").indexOf(it); LocalCombat.resetTransientState() },
            { PolyPlusConfig.localReach }, { if (AdminFeatures.enabled()) { PolyPlusConfig.localReach = it; PolyPlusConfig.save() } },
            activation = LocalCombat::reachKey, actions = listOf("Always", "Hold", "Toggle")),
        Module("Velocity", { PolyPlusConfig.localVelocityKey }, { listOf("Always", "Hold", "Toggle").getOrElse(PolyPlusConfig.localVelocityKeyMode) { "Always" } },
            { PolyPlusConfig.localVelocityKey = it; PolyPlusConfig.refreshCombatKeybinds() },
            { PolyPlusConfig.localVelocityKeyMode = listOf("Always", "Hold", "Toggle").indexOf(it); LocalCombat.resetTransientState() },
            { PolyPlusConfig.localVelocity }, { if (AdminFeatures.enabled()) { PolyPlusConfig.localVelocity = it; PolyPlusConfig.save() } },
            activation = LocalCombat::velocityKey, actions = listOf("Always", "Hold", "Toggle")),
        Module("No Hit Delay", { PolyPlusConfig.adminNoHitDelayBind }, { PolyPlusConfig.adminNoHitDelayBindAction },
            { PolyPlusConfig.adminNoHitDelayBind = it }, { PolyPlusConfig.adminNoHitDelayBindAction = it },
            { PolyPlusConfig.localNoHitDelay }, { if (AdminFeatures.enabled()) { PolyPlusConfig.localNoHitDelay = it; PolyPlusConfig.save() } }),
        Module("Chams", { PolyPlusConfig.adminChamsBind }, { PolyPlusConfig.adminChamsBindAction },
            { PolyPlusConfig.adminChamsBind = it }, { PolyPlusConfig.adminChamsBindAction = it }, { AdminChams.enabled }, AdminChams::setEnabled),
        Module("ESP", { PolyPlusConfig.adminEspBind }, { PolyPlusConfig.adminEspBindAction },
            { PolyPlusConfig.adminEspBind = it }, { PolyPlusConfig.adminEspBindAction = it }, { AdminESP.enabled }, AdminESP::setEnabled),
        Module("Scaffold", { PolyPlusConfig.adminScaffoldBind }, { PolyPlusConfig.adminScaffoldBindAction },
            { PolyPlusConfig.adminScaffoldBind = it }, { PolyPlusConfig.adminScaffoldBindAction = it }, { AdminScaffold.enabled }, AdminScaffold::setEnabled),
        Module("TpAura", { PolyPlusConfig.adminTpAuraBind }, { PolyPlusConfig.adminTpAuraBindAction },
            { PolyPlusConfig.adminTpAuraBind = it }, { PolyPlusConfig.adminTpAuraBindAction = it }, { AdminTpAura.enabled }, AdminTpAura::setEnabled),
        Module("TickBase", { PolyPlusConfig.adminTickBaseBind }, { PolyPlusConfig.adminTickBaseBindAction },
            { PolyPlusConfig.adminTickBaseBind = it }, { PolyPlusConfig.adminTickBaseBindAction = it }, { AdminTickBase.enabled }, AdminTickBase::setEnabled),
        Module("Backtrack", { PolyPlusConfig.adminBacktrackBind }, { PolyPlusConfig.adminBacktrackBindAction },
            { PolyPlusConfig.adminBacktrackBind = it }, { PolyPlusConfig.adminBacktrackBindAction = it }, { AdminBacktrack.enabled }, AdminBacktrack::setEnabled),
        Module("Aimbot", { PolyPlusConfig.adminAimbotBind }, { PolyPlusConfig.adminAimbotBindAction },
            { PolyPlusConfig.adminAimbotBind = it }, { PolyPlusConfig.adminAimbotBindAction = it }, { AdminAimbot.enabled }, AdminAimbot::setEnabled),
        Module("AutoTool", { PolyPlusConfig.adminAutoToolBind }, { PolyPlusConfig.adminAutoToolBindAction },
            { PolyPlusConfig.adminAutoToolBind = it }, { PolyPlusConfig.adminAutoToolBindAction = it }, { AdminAutoTool.enabled }, AdminAutoTool::setEnabled),
        Module("FastBreak", { PolyPlusConfig.adminFastBreakBind }, { PolyPlusConfig.adminFastBreakBindAction },
            { PolyPlusConfig.adminFastBreakBind = it }, { PolyPlusConfig.adminFastBreakBindAction = it }, { AdminFastBreak.enabled }, AdminFastBreak::setEnabled),
        Module("TriggerBot", { PolyPlusConfig.adminTriggerBotBind }, { PolyPlusConfig.adminTriggerBotBindAction },
            { PolyPlusConfig.adminTriggerBotBind = it }, { PolyPlusConfig.adminTriggerBotBindAction = it }, { AdminTriggerBot.enabled }, AdminTriggerBot::setEnabled),
    ) + AdminMovementModules.modules.map { movement ->
        when (movement.name) {
            "Eagle" -> Module(movement.name, { PolyPlusConfig.adminEagleBind }, { PolyPlusConfig.adminEagleBindAction },
                { PolyPlusConfig.adminEagleBind = it }, { PolyPlusConfig.adminEagleBindAction = it }, { movement.read("enabled") }, { movement.write("enabled", it) })
            "KeepSprint" -> Module(movement.name, { PolyPlusConfig.adminKeepSprintBind }, { PolyPlusConfig.adminKeepSprintBindAction },
                { PolyPlusConfig.adminKeepSprintBind = it }, { PolyPlusConfig.adminKeepSprintBindAction = it }, { movement.read("enabled") }, { movement.write("enabled", it) })
            else -> Module(movement.name, { PolyPlusConfig.adminNoJumpDelayBind }, { PolyPlusConfig.adminNoJumpDelayBindAction },
                { PolyPlusConfig.adminNoJumpDelayBind = it }, { PolyPlusConfig.adminNoJumpDelayBindAction = it }, { movement.read("enabled") }, { movement.write("enabled", it) })
        }
    }
    var recording by mutableStateOf<String?>(null)
        private set
    var revision by mutableIntStateOf(0)
        private set
    private var initialized = false
    private val heldKeys = hashSetOf<Int>()
    private val capture = BooleanSupplier { recording != null && AdminFeatures.enabled() }
    private var modifierCandidate: Int? = null
    fun initialize() {
        if (initialized) return
        initialized = true
        KeybindManager.addInputCapture(capture)
        eventHandler<KeyInputEvent> { event -> key(event.key, event.state); Unit }
        eventHandler<MouseInputEvent> { event -> mouse(event.button, event.state); Unit }
        eventHandler<WindowFocusEvent.Lost> { releaseHeld(); recording = null; Unit }
    }
    private fun mods() = heldKeys.fold(0) { mask, key -> mask or KeyModifiers.of(key).toInt() }.toByte()
    fun record(name: String) {
        if (!AdminFeatures.enabled() || modules.none { it.name == name }) return
        releaseHeld(); modifierCandidate = null; recording = name
    }
    fun cancelRecord(name: String) { if (recording == name) { recording = null; modifierCandidate = null } }
    fun displayedBindings(): List<Pair<String, OneConfigKeybind>> = if (AdminFeatures.enabled()) modules.map { it.name to it.binding() } else emptyList()
    fun unbind(name: String) {
        if (!AdminFeatures.enabled()) return
        modules.first { it.name == name }.writeBinding(OneConfigKeybind(null, null, KeyModifiers.NONE, 0L) { true })
        recording = null; revision++; PolyPlusConfig.save()
    }
    fun setAction(name: String, action: String) {
        if (!AdminFeatures.enabled()) return
        val module = modules.firstOrNull { it.name == name } ?: return
        if (action !in module.actions) return
        module.state.reset(); module.writeAction(action); revision++; PolyPlusConfig.save()
    }
    fun clear() { heldKeys.clear(); modules.forEach { it.activation?.invoke(false); it.state.reset() }; recording = null }
    private fun releaseHeld() {
        modules.forEach { module ->
            if (module.activation != null) module.activation.invoke(false)
            else if (module.state.held() && module.action() != "Toggle") module.enable(false)
            module.state.reset()
        }
        heldKeys.clear()
    }
    private fun applyRecord(code: Int, mouse: Boolean) {
        val module = modules.firstOrNull { it.name == recording } ?: return
        val mask = if (mouse) mods() else (mods().toInt() and KeyModifiers.of(code).toInt().inv()).toByte()
        module.writeBinding(OneConfigKeybind(if (mouse) null else intArrayOf(code), if (mouse) intArrayOf(code) else null, mask, 0L) { true })
        recording = null; modifierCandidate = null; revision++; PolyPlusConfig.save()
    }
    private fun key(code: Int, state: Int) {
        if (code == 0) return
        if (state == KeyInputEvent.PRESSED) heldKeys += code
        if (state == KeyInputEvent.RELEASED) heldKeys -= code
        if (!AdminFeatures.enabled()) { clear(); return }
        if (recording != null) {
            val keys = Platform.compatibility().keys()
            if (state == KeyInputEvent.PRESSED) when (code) {
                InputConstants.KEY_ESCAPE -> recording = null
                InputConstants.KEY_BACKSPACE, keys.keyDelete -> recording?.let(::unbind)
                else -> if (KeyModifiers.of(code) != KeyModifiers.NONE) modifierCandidate = code else applyRecord(code, false)
            }
            if (state == KeyInputEvent.RELEASED && modifierCandidate == code) applyRecord(code, false)
        } else {
            val currentMods = mods()
            for (module in modules) {
                val binding = module.binding()
                val match = binding.keyCodes?.contains(code) == true
                val modifierRelease = KeyModifiers.of(code) != KeyModifiers.NONE &&
                    KeyModifiers.has(binding.mods, KeyModifiers.of(code)) && !KeyModifiers.has(currentMods, KeyModifiers.of(code))
                if (module.activation != null) {
                    if (state == KeyInputEvent.PRESSED && match && KeyModifiers.has(currentMods, binding.mods) &&
                        ClientPlatform.currentScreen() == null && !TextInputFocus.isTyping && !KeybindManager.isInputCaptured() && InputConstants.KEY_F3 !in heldKeys)
                        module.activation.invoke(true)
                    if (state == KeyInputEvent.RELEASED && (match || modifierRelease)) module.activation.invoke(false)
                    continue
                }
                when (state) {
                    KeyInputEvent.PRESSED -> if (match && KeyModifiers.has(currentMods, binding.mods) &&
                        ClientPlatform.currentScreen() == null && !TextInputFocus.isTyping && !KeybindManager.isInputCaptured())
                        if (InputConstants.KEY_F3 !in heldKeys) module.enable(module.state.press(module.action().takeIf { it in listOf("Toggle", "Hold", "Smart") } ?: "Toggle", module.enabled(), System.nanoTime() / 1_000_000))
                    KeyInputEvent.REPEAT -> if (match) module.state.repeat()
                    KeyInputEvent.RELEASED -> if (module.state.held() && (match || modifierRelease))
                        module.enable(module.state.release(module.action(), module.enabled(), System.nanoTime() / 1_000_000, false))
                }
            }
        }
    }
    private fun mouse(button: Int, state: Int) {
        if (!AdminFeatures.enabled()) { clear(); return }
        if (recording != null) { if (state == 1) applyRecord(button, true); return }
        for (module in modules) if (module.binding().mouseBtns?.contains(button) == true) {
            if (module.activation != null) {
                if (state == 0) module.activation.invoke(false)
                else if (state == 1 && KeyModifiers.has(mods(), module.binding().mods) && ClientPlatform.currentScreen() == null && !TextInputFocus.isTyping && !KeybindManager.isInputCaptured()) module.activation.invoke(true)
                continue
            }
            if (state == 1 && KeyModifiers.has(mods(), module.binding().mods) && ClientPlatform.currentScreen() == null && !KeybindManager.isInputCaptured())
                module.enable(module.state.press(module.action().takeIf { it in listOf("Toggle", "Hold", "Smart") } ?: "Toggle", module.enabled(), System.nanoTime() / 1_000_000))
            else if (state == 0 && module.state.held())
                module.enable(module.state.release(module.action(), module.enabled(), System.nanoTime() / 1_000_000, true))
        }
    }
}
