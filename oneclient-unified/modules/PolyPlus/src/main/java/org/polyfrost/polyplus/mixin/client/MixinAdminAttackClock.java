/* CombatManager cooldown reset accounting, LiquidBounce 0.43.0, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.mixin.client;
//? if > 1.8.9 {
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
//? if >= 26.3
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
//? if < 26.3
//import net.minecraft.network.protocol.game.ServerboundSwingPacket;
//? if >= 26.1
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
//? if < 26.1 {
/*import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
*///?}
import org.polyfrost.polyplus.client.admin.combat.AdminCombatClock;
import org.polyfrost.polyplus.client.admin.simulation.SimulationScope;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Connection.class)
public class MixinAdminAttackClock {
    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"), cancellable = true)
    private void badlion$cooldown(Packet<?> packet, CallbackInfo ci) {
        if (SimulationScope.active()) { ci.cancel(); return; }
        //? if >= 26.3
        boolean swing = packet instanceof ServerboundPunchPacket;
        //? if < 26.3
        //boolean swing = packet instanceof ServerboundSwingPacket;
        if (swing || packet instanceof ServerboundSetCarriedItemPacket) AdminCombatClock.resetAttack();
        //? if >= 26.1 {
        if (packet instanceof ServerboundAttackPacket) AdminCombatClock.resetAttack();
        //?} else {
        /*if (packet instanceof ServerboundInteractPacket interact) interact.dispatch(new ServerboundInteractPacket.Handler() {
            public void onInteraction(InteractionHand hand) {}
            public void onInteraction(InteractionHand hand, Vec3 position) {}
            public void onAttack() { AdminCombatClock.resetAttack(); }
        });
        *///?}
    }
}
//?}
