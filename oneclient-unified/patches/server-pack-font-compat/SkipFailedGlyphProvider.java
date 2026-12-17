package org.badlion.compat.serverpack;

import com.mojang.blaze3d.font.GlyphProvider;
import java.util.List;
import java.util.Optional;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.client.gui.font.FontManager$BuilderResult")
public abstract class SkipFailedGlyphProvider {
    // safeLoad has already logged the failed provider. An empty contribution
    // keeps the providers that did load, including the built-in default glyphs.
    // Missing font references still follow vanilla's dependency checks.
    @Inject(method = "lambda$resolve$0", at = @At("RETURN"), cancellable = true)
    private void badlion$keepLoadedGlyphs(CallbackInfoReturnable<Optional<List<GlyphProvider.Conditional>>> result) {
        if (result.getReturnValue().isEmpty()) result.setReturnValue(Optional.of(List.of()));
    }
}
