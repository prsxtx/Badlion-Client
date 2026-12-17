//? if = 1.8.9 {
/*package org.polyfrost.polysprint.mixins;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.entity.living.player.PlayerEntity;
import org.polyfrost.polysprint.client.LegacyMovement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(PlayerEntity.class)
public abstract class Mixin_KeepSprint {
    @ModifyConstant(method = "attack", constant = @Constant(doubleValue = 0.6), require = 2)
    private double badlion$keepMomentum(double original) {
        return LegacyMovement.damping(this, original);
    }

    @Group(name = "badlionKeepSprintStop", min = 1)
    @Redirect(method = "attack", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/living/player/PlayerEntity;setSprinting(Z)V"), require = 0)
    private void badlion$keepSprint(PlayerEntity player, boolean sprinting) {
        if (sprinting || !LegacyMovement.keepSprint(player)) player.setSprinting(sprinting);
    }

    // The optional Forge addon uses the local-player owner in its overwritten attack body.
    @Group(name = "badlionKeepSprintStop", min = 1)
    @Redirect(method = "attack", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;setSprinting(Z)V"), require = 0)
    private void badlion$keepForgeSprint(LocalPlayer player, boolean sprinting) {
        if (sprinting || !LegacyMovement.keepSprint(player)) player.setSprinting(sprinting);
    }
}
*///?} else {
package org.polyfrost.polysprint.mixins;

import net.minecraft.SharedConstants;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(SharedConstants.class)
public abstract class Mixin_KeepSprint {}
//?}
