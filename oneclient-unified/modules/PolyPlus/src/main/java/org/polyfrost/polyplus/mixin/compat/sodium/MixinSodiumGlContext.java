package org.polyfrost.polyplus.mixin.compat.sodium;

//? if = 26.3 {
import com.bawnorton.mixinsquared.TargetHandler;
import com.moulberry.mixinconstraints.annotations.IfModLoaded;
import org.lwjgl.sdl.SDLVideo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@IfModLoaded(value = "sodium", minVersion = "0.9.4", maxVersion = "0.9.4")
@Mixin(targets = "com.mojang.renderpearl.backend.opengl.GlBackend", priority = 1500, remap = false)
public class MixinSodiumGlContext {
    @TargetHandler(mixin = "net.caffeinemc.mods.sodium.mixin.core.WindowMixin", name = "setAdditionalWindowHints")
    @ModifyArgs(method = "@MixinSquared:Handler", at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/sdl/SDLVideo;SDL_GL_SetAttribute(II)Z"), require = 0, remap = false)
    private void polyplus$keepGlValidation(Args args) {
        // Sodium 0.9.4 can crash in a no-error context on 26.3, even before a shader pack is selected.
        int attribute = args.get(0);
        if (attribute == SDLVideo.SDL_GL_CONTEXT_NO_ERROR) {
            args.set(1, 0);
        }
    }
}
//?}
