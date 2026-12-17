package org.polyfrost.behindyou.mixin.client;

import net.minecraft.client.Minecraft;
//? if > 1.8.9
import net.minecraft.world.entity.Entity;
//? if = 1.8.9
//import net.minecraft.entity.Entity;
import org.polyfrost.behindyou.client.FreeLook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public class Mixin_FreeLookInput {
    //? if > 1.8.9 {
    @Inject(method = "turn", at = @At("HEAD"), cancellable = true)
    private void orbitWithoutTurningPlayer(double horizontal, double vertical, CallbackInfo ci) {
        if ((Object) this == Minecraft.getInstance().player && FreeLook.turn(horizontal, vertical)) ci.cancel();
    }
    //?} else {
    /*@Inject(method = "updateLocalPlayerCamera", at = @At("HEAD"), cancellable = true)
    private void orbitWithoutTurningPlayer(float horizontal, float vertical, CallbackInfo ci) {
        if ((Object) this == Minecraft.getInstance().player && FreeLook.turn(horizontal, -vertical)) ci.cancel();
    }
    *///?}
}
