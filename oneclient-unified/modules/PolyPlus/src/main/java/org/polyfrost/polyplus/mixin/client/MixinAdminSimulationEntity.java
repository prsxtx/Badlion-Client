/* Native field access for the Minecraft Agent simulation port, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.mixin.client;
//? if > 1.8.9 {
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.polyfrost.polyplus.client.admin.simulation.NativeEntitySimulationAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
//? if >= 26.1
import net.minecraft.world.entity.EntityFluidInteraction;

@Mixin(Entity.class)
public abstract class MixinAdminSimulationEntity implements NativeEntitySimulationAccess {
    @Accessor("stuckSpeedMultiplier") public abstract Vec3 badlion$stuckSpeed();
    //? if >= 26.1 {
    @Shadow private EntityFluidInteraction fluidInteraction;
    public void badlion$updateFluids() { fluidInteraction.update((Entity)(Object)this, true); }
    //?} else {
    /*@Invoker("updateInWaterStateAndDoFluidPushing") protected abstract boolean badlion$fluids();
    public void badlion$updateFluids() { badlion$fluids(); }
    *///?}
}
//?}
