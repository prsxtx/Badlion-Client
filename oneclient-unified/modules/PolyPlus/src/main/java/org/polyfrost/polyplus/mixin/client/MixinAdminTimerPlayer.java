package org.polyfrost.polyplus.mixin.client;
import org.polyfrost.polyplus.client.admin.timing.AdminTimer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if > 1.8.9 {
import net.minecraft.client.player.LocalPlayer;
@Mixin(LocalPlayer.class)
//?} else {
/*import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
@Mixin(LocalClientPlayerEntity.class)
*///?}
public class MixinAdminTimerPlayer {
    @Inject(method="tick",at=@At("HEAD"))
    private void badlion$beforeTick(CallbackInfo ci) { AdminTimer.playerStart(this); }
    @Inject(method="tick",at=@At("RETURN"))
    private void badlion$afterTick(CallbackInfo ci) { AdminTimer.playerEnd(this); }
}
