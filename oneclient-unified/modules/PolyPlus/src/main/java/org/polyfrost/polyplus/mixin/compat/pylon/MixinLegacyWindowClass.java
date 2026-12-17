package org.polyfrost.polyplus.mixin.compat.pylon;

//? if =1.8.9 {
/*import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.apache.logging.log4j.LogManager;
import org.lwjgl.sdl.SDLError;
import org.lwjgl.sdl.SDL;
import org.lwjgl.system.JNI;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.Platform;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "pl.tomgirl.pylon.window.DisplaySdl", remap = false)
public abstract class MixinLegacyWindowClass {
    private static final int CS_OWNDC = 0x0020;
    private static final int CS_BYTEALIGNCLIENT = 0x1000;

    @WrapOperation(method = "initSdlVideo", at = @At(value = "INVOKE",
        target = "Lorg/lwjgl/sdl/SDLInit;SDL_Init(I)Z", remap = false), remap = false, require = 0)
    private boolean badlion$registerLegacyWindowClass(int flags, Operation<Boolean> initialize) {
        if (Platform.get() != Platform.WINDOWS) return initialize.call(flags);

        long register = SDL.getLibrary().getFunctionAddress("SDL_RegisterApp");
        long unregister = SDL.getLibrary().getFunctionAddress("SDL_UnregisterApp");
        if (register == 0 || unregister == 0) {
            LogManager.getLogger("Badlion Client").warn("SDL window class registration is unavailable");
            return initialize.call(flags);
        }

        boolean registered;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            // The SDL binding in Pylon 0.2.7 looks for a prefixed symbol. Use the exported SDL names.
            registered = JNI.invokePPZ(MemoryUtil.memAddress(stack.ASCII("LWJGL")), CS_OWNDC | CS_BYTEALIGNCLIENT, 0L, register);
            if (!registered) {
                LogManager.getLogger("Badlion Client").warn("Could not register the LWJGL window class: {}", SDLError.SDL_GetError());
            }
        }

        // The video subsystem takes its own reference when initialized.
        try {
            return initialize.call(flags);
        } finally {
            if (registered) JNI.invokeV(unregister);
        }
    }
}
*///?}
