package org.polyfrost.polysprint.mixins;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.badlion.client.AdminFeatures;
import org.polyfrost.polysprint.client.NoJumpDelayConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Administrator-only local repeat-jump cooldown removal; vanilla jump eligibility remains intact. */
@Mixin(LivingEntity.class)
public abstract class Mixin_NoJumpDelay {
    @Shadow private int noJumpDelay;

    @Inject(method = "aiStep", at = {@At("HEAD"), @At("RETURN")})
    private void badlion$removeJumpDelay(CallbackInfo ci) {
        if ((Object) this instanceof LocalPlayer && NoJumpDelayConfig.getEnabled() && AdminFeatures.enabled("nojumpdelay")) noJumpDelay = 0;
    }
}
