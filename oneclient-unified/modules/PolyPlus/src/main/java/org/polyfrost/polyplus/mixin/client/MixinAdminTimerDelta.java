package org.polyfrost.polyplus.mixin.client;

import org.polyfrost.polyplus.client.admin.timing.AdminTimer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
//? if > 1.8.9 {
import net.minecraft.client.DeltaTracker;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;

@Mixin(DeltaTracker.Timer.class)
public class MixinAdminTimerDelta {
    @Shadow private float deltaTicks;
    @Inject(method="advanceGameTime(J)I",at=@At(value="FIELD",target="Lnet/minecraft/client/DeltaTracker$Timer;deltaTicks:F",opcode=Opcodes.PUTFIELD,shift=At.Shift.AFTER))
    private void badlion$scale(CallbackInfoReturnable<Integer> ci) { deltaTicks=AdminTimer.scaleFrame(deltaTicks); }
    @ModifyReturnValue(method="getGameTimeDeltaPartialTick",at=@At("RETURN"))
    private float badlion$heldFrame(float original) { return AdminTimer.partial(original); }
}
//?} else {
/*import net.minecraft.client.TickTimer;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
@Mixin(TickTimer.class)
public class MixinAdminTimerDelta {
    @ModifyExpressionValue(method="advance",at=@At(value="FIELD",target="Lnet/minecraft/client/TickTimer;tpsScale:F"))
    private float badlion$scale(float original) { return AdminTimer.scaleFrame(original); }
}
*///?}
