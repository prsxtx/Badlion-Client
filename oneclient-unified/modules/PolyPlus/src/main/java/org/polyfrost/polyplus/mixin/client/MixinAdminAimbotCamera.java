package org.polyfrost.polyplus.mixin.client;
import org.polyfrost.polyplus.client.admin.AdminAimbot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if > 1.8.9 {
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.DeltaTracker;
//?} else {
/*import net.minecraft.client.render.GameRenderer;
*///?}
@Mixin(GameRenderer.class)
public class MixinAdminAimbotCamera {
    //? if >= 26.3 {
    @Inject(method = "update", at = @At("HEAD"))
    private void badlion$aim(DeltaTracker delta, CallbackInfo ci) { AdminAimbot.render(delta.getGameTimeDeltaPartialTick(false)); }
    //?} else if > 1.8.9 {
    /*@Inject(method = "renderLevel", at = @At("HEAD"))
    private void badlion$aim(DeltaTracker delta, CallbackInfo ci) { AdminAimbot.render(delta.getGameTimeDeltaPartialTick(false)); }
    *///?} else {
    /*@Inject(method = "renderWorld", at = @At("HEAD"))
    private void badlion$aim(float delta, long nanos, CallbackInfo ci) { AdminAimbot.render(delta); }
    *///?}
}
