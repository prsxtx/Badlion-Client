package org.polyfrost.polyplus.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import org.polyfrost.polyplus.client.features.LocalCombat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if > 1.8.9 {
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
//?} else {
/*import net.minecraft.client.network.handler.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.EntityEventS2CPacket;
import net.minecraft.network.packet.s2c.play.ExplosionS2CPacket;
import net.minecraft.entity.Entity;
*///?}

//? if > 1.8.9
@Mixin(ClientPacketListener.class)
//? if = 1.8.9
//@Mixin(ClientPlayNetworkHandler.class)
@SuppressWarnings("UnnecessarilyFullyQualified")
public class MixinAdminCombatPackets {
    //? if > 1.8.9 {
    //? if >= 1.21.10 {
    @WrapOperation(method = "handleSetEntityMotion", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/Entity;lerpMotion(Lnet/minecraft/world/phys/Vec3;)V"))
    private void badlion$incomingVelocity(Entity entity, Vec3 movement, Operation<Void> original) {
        if (!LocalCombat.scaleReceivedVelocity(entity)) {
            original.call(entity, movement);
            return;
        }
        org.badlion.titans.geometry.Vec3 result = LocalCombat.transformVelocity(
            badlion$vector(entity.getDeltaMovement()), badlion$vector(movement), false);
        original.call(entity, new Vec3(result.x, result.y, result.z));
    }
    //?} else {
    /*@WrapOperation(method = "handleSetEntityMotion", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/Entity;lerpMotion(DDD)V"))
    private void badlion$incomingVelocity(Entity entity, double x, double y, double z, Operation<Void> original) {
        if (!LocalCombat.scaleReceivedVelocity(entity)) {
            original.call(entity, x, y, z);
            return;
        }
        org.badlion.titans.geometry.Vec3 result = LocalCombat.transformVelocity(
            badlion$vector(entity.getDeltaMovement()), new org.badlion.titans.geometry.Vec3(x, y, z), false);
        original.call(entity, result.x, result.y, result.z);
    }
    *///?}

    @Unique
    private static org.badlion.titans.geometry.Vec3 badlion$vector(Vec3 value) {
        return new org.badlion.titans.geometry.Vec3(value.x, value.y, value.z);
    }

    @WrapMethod(method = "handleExplosion")
    private void badlion$explosionVelocity(ClientboundExplodePacket packet, Operation<Void> original) {
        Entity player = Minecraft.getInstance().player;
        if (!LocalCombat.scaleReceivedExplosion(player)) {
            original.call(packet);
            return;
        }
        org.badlion.titans.geometry.Vec3 before = badlion$vector(player.getDeltaMovement());
        original.call(packet);
        org.badlion.titans.geometry.Vec3 result = LocalCombat.transformVelocity(before, badlion$vector(player.getDeltaMovement()), true);
        player.setDeltaMovement(result.x, result.y, result.z);
    }

    @Inject(method = "handleDamageEvent", at = @At("TAIL"))
    private void badlion$confirmedHit(ClientboundDamageEventPacket packet, CallbackInfo ci) {
        if (packet.sourceCauseId() >= 0) LocalCombat.confirmedDamage(packet.entityId(), packet.sourceCauseId());
    }
    //?} else {
    /*@WrapOperation(method = "handleEntityVelocity", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/entity/Entity;lerpVelocity(DDD)V"))
    private void badlion$incomingVelocity(Entity entity, double x, double y, double z, Operation<Void> original) {
        if (!LocalCombat.scaleReceivedVelocity(entity)) {
            original.call(entity, x, y, z);
            return;
        }
        org.badlion.titans.geometry.Vec3 result = LocalCombat.transformVelocity(
            badlion$vector(entity), new org.badlion.titans.geometry.Vec3(x, y, z), false);
        original.call(entity, result.x, result.y, result.z);
    }

    @Unique
    private static org.badlion.titans.geometry.Vec3 badlion$vector(Entity entity) {
        return new org.badlion.titans.geometry.Vec3(entity.velocityX, entity.velocityY, entity.velocityZ);
    }

    @WrapMethod(method = "handleExplosion")
    private void badlion$explosionVelocity(ExplosionS2CPacket packet, Operation<Void> original) {
        Entity player = Minecraft.getInstance().player;
        if (!LocalCombat.scaleReceivedExplosion(player)) {
            original.call(packet);
            return;
        }
        org.badlion.titans.geometry.Vec3 before = badlion$vector(player);
        original.call(packet);
        org.badlion.titans.geometry.Vec3 result = LocalCombat.transformVelocity(before, badlion$vector(player), true);
        player.velocityX = result.x;
        player.velocityY = result.y;
        player.velocityZ = result.z;
    }

    @Inject(method = "handleEntityEvent", at = @At("TAIL"))
    private void badlion$confirmedHit(EntityEventS2CPacket packet, CallbackInfo ci) {
        // 1.8.9 supplies the hurt event, correlated with a recent attack on this target.
        if (packet.getEvent() != 2 || Minecraft.getInstance().world == null) return;
        Entity target = packet.getEntity(Minecraft.getInstance().world);
        if (target != null) LocalCombat.confirmedDamage(target.getNetworkId(), -1);
    }
    *///?}
}
