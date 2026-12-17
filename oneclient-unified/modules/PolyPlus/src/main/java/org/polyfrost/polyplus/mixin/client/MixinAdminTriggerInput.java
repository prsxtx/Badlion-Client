package org.polyfrost.polyplus.mixin.client;
import net.minecraft.client.Minecraft;
import org.polyfrost.polyplus.client.admin.AdminTriggerBot;
import org.polyfrost.polyplus.client.admin.combat.AdminMissTimeAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MixinAdminTriggerInput implements AdminMissTimeAccess {
    //? if > 1.8.9 {
    @Accessor("missTime") public abstract int badlion$missTime();
    @Inject(method = "handleKeybinds", at = @At("HEAD"))
    //?} else {
    /*@Accessor("attackCooldown") public abstract int badlion$missTime();
    @Inject(method = "tick", at = @At("HEAD"))
    *///?}
    private void badlion$attacker(CallbackInfo ci) { AdminTriggerBot.beforeInput(); }
}
