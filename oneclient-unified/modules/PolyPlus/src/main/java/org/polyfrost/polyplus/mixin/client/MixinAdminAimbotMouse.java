package org.polyfrost.polyplus.mixin.client;
import org.polyfrost.polyplus.client.admin.AdminAimbot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if > 1.8.9 {
import net.minecraft.world.entity.Entity;
//?} else {
/*import net.minecraft.entity.Entity;
*///?}
@Mixin(Entity.class)
public class MixinAdminAimbotMouse {
    //? if > 1.8.9 {
    @Inject(method = "turn", at = @At("HEAD"))
    private void badlion$manualAim(double yaw, double pitch, CallbackInfo ci) { AdminAimbot.mouseTurn(this, yaw, pitch); }
    //?} else {
    /*@Inject(method = "updateLocalPlayerCamera", at = @At("HEAD"))
    private void badlion$manualAim(float yaw, float pitch, CallbackInfo ci) { AdminAimbot.mouseTurn(this, yaw, -pitch); }
    *///?}
}
