package badlion.test.esp;

import badlion.test.guard.VisualStateGuard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "org.polyfrost.polyplus.client.admin.visual.VisualGl", remap = false)
public class VisualPostStateMixin {
    @Inject(method = "pass", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glDrawArrays(III)V", remap = false), remap = false)
    private void badlion$checkEffectState(CallbackInfo ci) { VisualStateGuard.beforeEffectDraw(); }
}
