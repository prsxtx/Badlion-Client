package badlion.test.esp;

import badlion.test.guard.VisualStateGuard;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "org.polyfrost.polyplus.client.admin.visual.VisualModels", remap = false)
public class VisualModelStateMixin {
    @Inject(method = "render", at = @At("HEAD"), remap = false)
    private void badlion$checkNativeState(CallbackInfo ci) {
        VisualStateGuard.beforeModel();
    }
}
