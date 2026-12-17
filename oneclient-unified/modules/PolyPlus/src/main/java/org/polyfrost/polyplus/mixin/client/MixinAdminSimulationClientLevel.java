/* Simulation audiovisual isolation from Minecraft Agent, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.mixin.client;
import org.polyfrost.polyplus.client.admin.simulation.SimulationScope;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if > 1.8.9 {
import net.minecraft.client.multiplayer.ClientLevel;
@Mixin(ClientLevel.class)
//?} else {
/*import net.minecraft.client.world.ClientWorld;
@Mixin(ClientWorld.class)
*///?}
public class MixinAdminSimulationClientLevel {
    //? if >= 1.21.10 {
    @Inject(method = {"doAddParticle", "playSound", "playLocalSound", "playPlayerSound", "levelEvent"}, at = @At("HEAD"), cancellable = true)
    //?} else if > 1.8.9 {
    /*@Inject(method = {"addParticle", "addAlwaysVisibleParticle", "playSound", "playLocalSound", "levelEvent"}, at = @At("HEAD"), cancellable = true)
    *///?} else {
    /*@Inject(method = "playSound", at = @At("HEAD"), cancellable = true)
    *///?}
    private void badlion$hideSimulation(CallbackInfo ci) { if (SimulationScope.active()) ci.cancel(); }
}
