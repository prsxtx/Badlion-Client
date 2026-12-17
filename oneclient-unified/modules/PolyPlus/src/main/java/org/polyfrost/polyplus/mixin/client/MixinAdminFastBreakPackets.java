/*
 * FastBreak AbortAnother mode ported from LiquidBounce 0.43.0 ModuleFastBreak.
 * Copyright (c) 2015 - 2026 CCBlueX
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.polyfrost.polyplus.mixin.client;

import net.minecraft.network.Connection;
import org.polyfrost.polyplus.client.admin.AdminFastBreak;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if > 1.8.9 {
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
//?} else {
/*import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.PlayerHandActionC2SPacket;
*///?}

@Mixin(Connection.class)
public class MixinAdminFastBreakPackets {
    //? if > 1.8.9 {
    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"))
    private void badlion$abortAnother(Packet<?> packet, CallbackInfo ci) {
        if (packet instanceof ServerboundPlayerActionPacket action &&
            action.getAction() == ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK &&
            AdminFastBreak.abortAnother()) {
            ((Connection)(Object)this).send(new ServerboundPlayerActionPacket(
                ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK, action.getPos().above(), action.getDirection()));
        }
    }
    //?} else {
    /*@Inject(method = "send(Lnet/minecraft/network/packet/Packet;)V", at = @At("HEAD"))
    private void badlion$abortAnother(Packet<?> packet, CallbackInfo ci) {
        if (packet instanceof PlayerHandActionC2SPacket action &&
            action.getAction() == PlayerHandActionC2SPacket.Action.STOP_DESTROY_BLOCK &&
            AdminFastBreak.abortAnother()) {
            ((Connection)(Object)this).send(new PlayerHandActionC2SPacket(
                PlayerHandActionC2SPacket.Action.ABORT_DESTROY_BLOCK, action.getPos().up(), action.getFace()));
        }
    }
    *///?}
}
