/* Minecraft frame-loop hooks adapted from LiquidBounce, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Minecraft;
import org.objectweb.asm.Opcodes;
import org.polyfrost.polyplus.client.admin.timing.AdminTimer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=Minecraft.class,priority=1200)
public class MixinAdminTimerLoop {
    @Inject(method="tick",at=@At("HEAD"))
    private void badlion$timeTick(CallbackInfo ci) { AdminTimer.gameTick(); }
    //? if > 1.8.9 {
    @Inject(method="runTick",at=@At("HEAD"))
    private void badlion$frame(boolean advance,CallbackInfo ci) { AdminTimer.frameStart(); }
    @Inject(method="runTick",at=@At(value="INVOKE",target="Lnet/minecraft/client/Minecraft;runAllTasks()V"))
    private void badlion$packets(boolean advance,CallbackInfo ci) { AdminTimer.beforePackets(); }
    @ModifyExpressionValue(method="runTick",at=@At(value="INVOKE",target="Ljava/lang/Math;min(II)I"))
    private int badlion$frameBound(int original,@Local(ordinal=1) int index) { return AdminTimer.frameTicks(original,index); }
    //?} else {
    /*@Inject(method="runGame",at=@At("HEAD"))
    private void badlion$frame(CallbackInfo ci) { AdminTimer.frameStart(); }
    @Inject(method="runGame",at=@At(value="INVOKE_STRING",target="Lnet/minecraft/util/profiler/Profiler;push(Ljava/lang/String;)V",args="ldc=scheduledExecutables"))
    private void badlion$packets(CallbackInfo ci) { AdminTimer.beforePackets(); }
    @ModifyExpressionValue(method="runGame",at=@At(value="FIELD",target="Lnet/minecraft/client/TickTimer;ticksThisFrame:I"))
    private int badlion$frameBound(int original,@Local(ordinal=0) int index) { return AdminTimer.frameTicks(original,index); }
    @ModifyExpressionValue(method="runGame",at=@At(value="FIELD",target="Lnet/minecraft/client/TickTimer;partialTick:F",opcode=Opcodes.GETFIELD))
    private float badlion$heldFrame(float original) { return AdminTimer.partial(original); }
    *///?}
}
