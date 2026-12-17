package org.polyfrost.polyplus

import org.polyfrost.polyplus.client.PolyPlusClient
//? if fabric {
import org.badlion.client.fonts.ClientFonts
import org.polyfrost.polydium.client.perf.FontGeneration
//?}

//? if fabric || ornithe {
import net.fabricmc.api.ClientModInitializer
//?}

//? if ornithe {
/*import net.minecraft.client.options.KeyBinding
import net.ornithemc.osl.keybinds.api.KeybindEvents
import net.ornithemc.osl.keybinds.api.KeybindRegistry
import org.lwjgl.input.Keyboard
*///?}

class PolyPlusEntrypoint
//? if fabric || ornithe {
    : ClientModInitializer
//?}
{

    //? if fabric || ornithe {
    override
    //?}
    fun onInitializeClient(
    ) {
        //? if fabric {
        ClientFonts.setNativeCacheInvalidator(FontGeneration::bump)
        //?}
        PolyPlusClient.initialize()

        //? if ornithe {
        /*KeybindEvents.REGISTER_KEYBINDS.register {
            dropModifier = KeybindRegistry.register("Drop Stack Modifier", Keyboard.KEY_NONE, PolyPlusConstants.DISPLAY_NAME)
            hideScreen = KeybindRegistry.register("Hide Screen", Keyboard.KEY_F1, PolyPlusConstants.DISPLAY_NAME)
            customDebug = KeybindRegistry.register("Custom F3", Keyboard.KEY_F3, PolyPlusConstants.DISPLAY_NAME)
            clearShaders = KeybindRegistry.register("Clear Vanilla Shaders", Keyboard.KEY_F4, PolyPlusConstants.DISPLAY_NAME)
        }
        *///?}
    }

    //? if ornithe {
    /*companion object {
        lateinit var dropModifier: KeyBinding
        lateinit var hideScreen: KeyBinding
        lateinit var customDebug: KeyBinding
        lateinit var clearShaders: KeyBinding

        @JvmStatic
        fun remap(binding: KeyBinding, vanillaKey: Int): Int =
            binding.keyCode.takeIf { it != Keyboard.KEY_NONE } ?: vanillaKey
    }
    *///?}

}
