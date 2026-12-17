package org.polyfrost.polyplus.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.polyfrost.polyplus.client.features.LocalCombat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
//? if > 1.8.9 {
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
//? if >= 26.2
import net.minecraft.world.damagesource.DamageSource;
//?} else {
/*import net.minecraft.entity.Entity;
import net.minecraft.entity.living.LivingEntity;
*///?}

@Mixin(LivingEntity.class)
@SuppressWarnings("UnnecessarilyFullyQualified")
public class MixinLocalCombatKnockback {
    //? if > 1.8.9 {
    //? if >= 26.2 {
    @WrapMethod(method = "knockback(DDDLnet/minecraft/world/damagesource/DamageSource;FZ)V")
    private void badlion$scaleKnockback(double strength, double x, double z, DamageSource source,
                                         float vertical, boolean contact, Operation<Void> original) {
        badlion$scaleKnockback(() -> original.call(strength, x, z, source, vertical, contact));
    }
    //?} else {
    /*@WrapMethod(method = "knockback(DDD)V")
    private void badlion$scaleKnockback(double strength, double x, double z, Operation<Void> original) {
        badlion$scaleKnockback(() -> original.call(strength, x, z));
    }
    *///?}

    @Unique
    private void badlion$scaleKnockback(Runnable original) {
        LivingEntity entity = (LivingEntity) (Object) this;
        if (!LocalCombat.scaleKnockback(entity)) {
            original.run();
            return;
        }
        Vec3 before = entity.getDeltaMovement();
        original.run();
        Vec3 after = entity.getDeltaMovement();
        org.badlion.titans.geometry.Vec3 result = LocalCombat.transformVelocity(
            new org.badlion.titans.geometry.Vec3(before.x, before.y, before.z),
            new org.badlion.titans.geometry.Vec3(after.x, after.y, after.z), false);
        entity.setDeltaMovement(result.x, result.y, result.z);
    }
    //?} else {
    /*@WrapMethod(method = "applyKnockback")
    private void badlion$scaleKnockback(Entity source, float strength, double x, double z, Operation<Void> original) {
        LivingEntity entity = (LivingEntity) (Object) this;
        if (!LocalCombat.scaleKnockback(entity)) {
            original.call(source, strength, x, z);
            return;
        }
        double beforeX = entity.velocityX;
        double beforeY = entity.velocityY;
        double beforeZ = entity.velocityZ;
        original.call(source, strength, x, z);
        org.badlion.titans.geometry.Vec3 result = LocalCombat.transformVelocity(
            new org.badlion.titans.geometry.Vec3(beforeX, beforeY, beforeZ),
            new org.badlion.titans.geometry.Vec3(entity.velocityX, entity.velocityY, entity.velocityZ), false);
        entity.velocityX = result.x;
        entity.velocityY = result.y;
        entity.velocityZ = result.z;
    }
    *///?}
}
