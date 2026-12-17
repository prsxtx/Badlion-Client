package org.polyfrost.polyplus.client.features

import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.Minecraft
import org.badlion.client.input.XInputController
import org.polyfrost.oneconfig.api.event.v1.eventHandler
import org.polyfrost.oneconfig.api.event.v1.events.TickEvent
import org.polyfrost.oneconfig.api.event.v1.events.WindowFocusEvent
import org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig as Options
import org.polyfrost.polyplus.client.gui.PolyPlusOneConfigIntegration
import org.polyfrost.polyplus.client.utils.ClientPlatform
//? if > 1.8.9 {
import net.minecraft.client.KeyMapping as ControlKey
//?} else {
/*import net.minecraft.client.options.KeyBinding as ControlKey
*///?}

/** Controller requests share Minecraft key mappings; physical keyboard input wins on release. */
object ControllerInput {
    private val reader = XInputController()
    private val owned = mutableSetOf<ControlKey>()
    private var lastButtons = 0
    private var initialized = false
    private var lastFrame = 0L
    private val buttonMasks = intArrayOf(0x1000, 0x2000, 0x4000, 0x8000, 0x100, 0x200, 0x40, 0x80, 0x20, 0)
    var status = "Controller disabled"; private set
    private val physical by lazy {
        runCatching { Class.forName("org.polyfrost.polysprint.client.PolySprintClient").getMethod("isKeyPhysicallyDown", ControlKey::class.java) }.getOrNull()
    }
    fun initialize() {
        if (initialized) return
        initialized = true
        eventHandler<TickEvent.Start> { tick(); Unit }
        eventHandler<WindowFocusEvent.Lost> { release(); Unit }
    }
    private fun physicallyDown(key: ControlKey) = runCatching { physical?.invoke(null, key) == true }.getOrDefault(false)
    private fun write(key: ControlKey, held: Boolean, click: Boolean = false) {
        val before = key in owned
        if (!held && !before) return
        if (held) owned.add(key) else owned.remove(key)
        //? if > 1.8.9 {
        key.setDown(held || physicallyDown(key))
        if (click && held && !before) ControlKey.click(InputConstants.getKey(key.saveString()))
        //?} else {
        /*ControlKey.set(key.keyCode, held || physicallyDown(key))
        if (click && held && !before) ControlKey.click(key.keyCode)
        *///?}
    }
    private fun release() { owned.toList().forEach { write(it, false) }; lastButtons = 0; lastFrame = 0L }
    fun tick() {
        val mc = Minecraft.getInstance()
        if (!Options.controllerEnabled || !mc.isWindowActive) { release(); status = "Controller disabled or window unfocused"; return }
        val state = reader.read(Options.controllerDevice.coerceIn(0, 3))
        if (state == null) { release(); status = "No XInput controller in this slot"; return }
        status = "Controller ${Options.controllerDevice + 1} connected"
        val pressed = state.buttons() and lastButtons.inv(); lastButtons = state.buttons()
        if (pressed and 0x10 != 0) {
            if (ClientPlatform.currentScreen() == null) PolyPlusOneConfigIntegration.openSettings() else ClientPlatform.setScreen(null)
        }
        if (ClientPlatform.currentScreen() != null || mc.player == null) {
            owned.toList().forEach { write(it, false) }; lastFrame = 0L
            val screen = ClientPlatform.currentScreen() ?: return
            // Navigation uses Minecraft's normal screen events, without typing characters.
            val key = when {
                pressed and 0x1000 != 0 -> InputConstants.KEY_RETURN
                pressed and 0x2000 != 0 -> InputConstants.KEY_ESCAPE
                pressed and 0x0001 != 0 -> InputConstants.KEY_UP
                pressed and 0x0002 != 0 -> InputConstants.KEY_DOWN
                pressed and 0x0004 != 0 -> InputConstants.KEY_LEFT
                pressed and 0x0008 != 0 -> InputConstants.KEY_RIGHT
                else -> return
            }
            //? if >=1.21.10 {
            screen.keyPressed(net.minecraft.client.input.KeyEvent(key, 0, 0))
            //?} elif >1.8.9 {
            /*screen.keyPressed(key, 0, 0)
            *///?} else {
            /*if (key == InputConstants.KEY_ESCAPE) ClientPlatform.setScreen(null)
            *///?}
            return
        }
        val o = mc.options
        val dead = Options.controllerDeadZone.coerceIn(.05f, .8f).toDouble()
        val x = state.leftX(); val y = state.leftY()
        //? if > 1.8.9 {
        write(o.keyUp, y > dead); write(o.keyDown, y < -dead); write(o.keyLeft, x < -dead); write(o.keyRight, x > dead)
        val jump = o.keyJump; val sneak = o.keyShift; val sprint = o.keySprint; val attack = o.keyAttack; val use = o.keyUse
        //?} else {
        /*write(o.forwardKey, y > dead); write(o.backKey, y < -dead); write(o.leftKey, x < -dead); write(o.rightKey, x > dead)
        val jump = o.jumpKey; val sneak = o.sneakKey; val sprint = o.sprintKey; val attack = o.attackKey; val use = o.useKey
        *///?}
        val swap = Options.controllerProfile == 1
        val custom = Options.controllerProfile == 2
        fun button(index: Int): Boolean = state.buttons() and buttonMasks.getOrElse(index) { 0 } != 0
        fun action(index: Int): Boolean = when (index) { 0 -> state.rightTrigger() > 64; 1 -> state.leftTrigger() > 64; in 2..7 -> button(index - 2); else -> false }
        write(jump, if (custom) button(Options.controllerJump) else button(if (swap) 1 else 0))
        write(sneak, if (custom) button(Options.controllerSneak) else button(if (swap) 0 else 1))
        write(sprint, button(if (custom) Options.controllerSprint else 6))
        write(attack, action(if (custom) Options.controllerAttack else 0), true)
        write(use, action(if (custom) Options.controllerUse else 1), true)
    }
    fun frame() {
        val now = System.nanoTime(); val previous = lastFrame; lastFrame = now
        val mc = Minecraft.getInstance()
        if (!Options.controllerEnabled || !mc.isWindowActive || mc.player == null || ClientPlatform.currentScreen() != null || previous == 0L) return
        val state = reader.read(Options.controllerDevice.coerceIn(0, 3)) ?: return
        val dead = Options.controllerDeadZone.coerceIn(.05f, .8f)
        fun axis(value: Double) = if (kotlin.math.abs(value) <= dead) 0.0 else kotlin.math.sign(value) * (kotlin.math.abs(value) - dead) / (1 - dead)
        val seconds = ((now - previous) / 1e9).coerceIn(0.0, .05)
        val sensitivity = Options.controllerSensitivity.coerceIn(30, 360) * seconds
        val player = mc.player ?: return
        //? if > 1.8.9 {
        player.yRot += (axis(state.rightX()) * sensitivity).toFloat()
        player.xRot = (player.xRot - axis(state.rightY()) * sensitivity * if (Options.controllerInvertY) -1 else 1).toFloat().coerceIn(-90f, 90f)
        //?} else {
        /*player.yaw += (axis(state.rightX()) * sensitivity).toFloat()
        player.pitch = (player.pitch - axis(state.rightY()) * sensitivity * if (Options.controllerInvertY) -1 else 1).toFloat().coerceIn(-90f, 90f)
        *///?}
    }
}
