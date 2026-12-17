package org.badlion.compat.overlayblur;

import org.objectweb.asm.Opcodes;
import org.polyfrost.oneconfig.internal.ThemeConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "org.polyfrost.polyplus.client.gui.OverlayScreen", remap = false)
public abstract class OverlayBlurMixin {
    @Redirect(method = "blurAlpha()F", at = @At(value = "FIELD", opcode = Opcodes.GETSTATIC,
        target = "Lorg/polyfrost/oneconfig/internal/OneConfigConfig;enableBackgroundBlur:Z"), require = 1)
    private boolean readThemeBlur() {
        return ThemeConfig.enableBackgroundBlur;
    }
}
