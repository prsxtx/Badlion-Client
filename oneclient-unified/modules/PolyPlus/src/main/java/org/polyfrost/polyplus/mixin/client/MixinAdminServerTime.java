/* ServerObserver time measurements from LiquidBounce 0.43.0, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.mixin.client;
import org.polyfrost.polyplus.client.admin.combat.AdminCombatClock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if > 1.8.9 {
import net.minecraft.client.multiplayer.ClientPacketListener;
@Mixin(ClientPacketListener.class)
//?} else {
/*import net.minecraft.client.network.handler.ClientPlayNetworkHandler;
@Mixin(ClientPlayNetworkHandler.class)
*///?}
public class MixinAdminServerTime {
    //? if > 1.8.9
    @Inject(method = "handleSetTime", at = @At("TAIL"))
    //? if = 1.8.9
    //@Inject(method = "handleWorldTime", at = @At("TAIL"))
    private void badlion$serverTime(CallbackInfo ci) { AdminCombatClock.timeUpdate(); }
}
