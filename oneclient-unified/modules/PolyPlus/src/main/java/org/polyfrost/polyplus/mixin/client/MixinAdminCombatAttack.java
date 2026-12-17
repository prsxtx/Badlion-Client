package org.polyfrost.polyplus.mixin.client;

import org.polyfrost.polyplus.client.features.LocalCombat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if > 1.8.9 {
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

@Mixin(MultiPlayerGameMode.class)
//?} else {
/*import net.minecraft.client.ClientPlayerInteractionManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.living.player.PlayerEntity;

@Mixin(ClientPlayerInteractionManager.class)
*///?}
public class MixinAdminCombatAttack {
    //? if > 1.8.9 {
    @Inject(method = "attack", at = @At("HEAD"))
    private void badlion$comboAttempt(Player player, Entity target, CallbackInfo ci) {
        LocalCombat.attackAttempt(target);
    }
    //?} else {
    /*@Inject(method = "attackEntity", at = @At("HEAD"))
    private void badlion$comboAttempt(PlayerEntity player, Entity target, CallbackInfo ci) {
        LocalCombat.attackAttempt(target);
    }
    *///?}
}
