/* Simulation world isolation from Minecraft Agent, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.mixin.client;
import org.polyfrost.polyplus.client.admin.simulation.SimulationScope;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//? if > 1.8.9 {
import net.minecraft.world.level.Level;
@Mixin(Level.class)
//?} else {
/*import net.minecraft.world.World;
@Mixin(World.class)
*///?}
public class MixinAdminSimulationLevel {
    //? if > 1.8.9
    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z", at = @At("HEAD"), cancellable = true)
    //? if = 1.8.9
    //@Inject(method = "setBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/BlockState;I)Z", at = @At("HEAD"), cancellable = true)
    private void badlion$keepWorld(CallbackInfoReturnable<Boolean> ci) {
        if (SimulationScope.active()) ci.setReturnValue(false);
    }
}
