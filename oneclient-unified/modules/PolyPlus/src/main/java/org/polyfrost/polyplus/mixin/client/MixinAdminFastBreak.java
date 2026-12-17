/*
 * FastBreak behavior ported from LiquidBounce 0.43.0 ModuleFastBreak.
 * Copyright (c) 2015 - 2026 CCBlueX
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.polyfrost.polyplus.mixin.client;

import org.polyfrost.polyplus.client.admin.AdminFastBreak;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if > 1.8.9 {
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
@Mixin(MultiPlayerGameMode.class)
//?} else {
/*import net.minecraft.client.ClientPlayerInteractionManager;
@Mixin(ClientPlayerInteractionManager.class)
*///?}
public class MixinAdminFastBreak {
    //? if > 1.8.9 {
    @Shadow private int destroyDelay;
    @Shadow private float destroyProgress;
    //?} else {
    /*@Shadow private int miningCooldown;
    @Shadow private float miningProgress;
    *///?}
    @Unique private boolean badlion$fastBreakWasActive;

    @Inject(method = "tick", at = @At("HEAD"))
    private void badlion$fastBreak(CallbackInfo ci) {
        boolean permitted = AdminFastBreak.permitted();
        boolean active = permitted && AdminFastBreak.active();
        //? if > 1.8.9 {
        if (active) {
            destroyDelay = 0;
            if (destroyProgress > AdminFastBreak.breakDamage()) destroyProgress = 1f;
        } else if (!permitted && badlion$fastBreakWasActive) {
            destroyDelay = 5;
        }
        //?} else {
        /*if (active) {
            miningCooldown = 0;
            if (miningProgress > AdminFastBreak.breakDamage()) miningProgress = 1f;
        } else if (!permitted && badlion$fastBreakWasActive) {
            miningCooldown = 5;
        }
        *///?}
        badlion$fastBreakWasActive = permitted;
    }
}
