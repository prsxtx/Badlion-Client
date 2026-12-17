package org.polyfrost.polyplus.mixin.client;
//? if > 1.8.9 {
import net.minecraft.client.renderer.GameRenderer;
//?} else {
/*import net.minecraft.client.render.GameRenderer;
import org.polyfrost.polyplus.client.admin.aiming.AdminTargetRenderer;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
*///?}
import org.spongepowered.asm.mixin.Mixin;
@Mixin(GameRenderer.class)
public class MixinAdminTargetWorld {
    //? if = 1.8.9 {
    /*@Inject(method = "render(IFJ)V", at = @At(value = "INVOKE_STRING", target = "Lnet/minecraft/util/profiler/Profiler;swap(Ljava/lang/String;)V", args = "ldc=hand"))
    private void badlion$targets(int pass, float delta, long nanos, CallbackInfo ci) { AdminTargetRenderer.renderLegacy(delta); }
    *///?}
}
