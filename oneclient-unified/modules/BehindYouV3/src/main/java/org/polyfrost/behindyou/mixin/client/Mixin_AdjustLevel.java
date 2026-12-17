package org.polyfrost.behindyou.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
//? if > 1.8.9 {
import net.minecraft.client.Camera;
//?} else {
/*import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.entity.Entity;
import org.objectweb.asm.Opcodes;
*///?}
import org.polyfrost.behindyou.client.BehindYouClient;
import org.polyfrost.behindyou.client.BehindYouConfig;
import org.polyfrost.behindyou.client.FreeLook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
//? if > 1.8.9 {
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
//?}
//? if = 1.8.9
//import org.spongepowered.asm.mixin.injection.ModifyVariable;

//? if > 1.8.9 {
@Mixin(Camera.class)
public class Mixin_AdjustLevel {
    //? if >=26.1 {
    @ModifyArgs(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setRotation(FF)V"))
    //?} else
    //@ModifyArgs(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setRotation(FF)V"))
    private void orbitCamera(Args args) {
        if (FreeLook.isActive()) { args.set(0, FreeLook.getYaw()); args.set(1, FreeLook.getPitch()); }
    }

    //? if >=26.1 {
    @WrapOperation(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"))
    //?} else
    //@WrapOperation(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"))
    private float adjustLevel(Camera instance, float zoom, Operation<Float> original) {
        float maxZoom = original.call(instance, zoom);

        if (BehindYouConfig.INSTANCE.isEnabled()) {
            return (float) BehindYouClient.getLevel(maxZoom);
        } else {
            return maxZoom;
        }
    }
}
//?} else {
/*@Mixin(GameRenderer.class)
public class Mixin_AdjustLevel {
    @WrapOperation(method = "transformCamera", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/Entity;yaw:F", opcode = Opcodes.GETFIELD))
    private float orbitYaw(Entity entity, Operation<Float> original) {
        return FreeLook.isActive() ? FreeLook.getYaw() : original.call(entity);
    }

    @WrapOperation(method = "transformCamera", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/Entity;lastYaw:F", opcode = Opcodes.GETFIELD))
    private float orbitLastYaw(Entity entity, Operation<Float> original) {
        return FreeLook.isActive() ? FreeLook.getYaw() : original.call(entity);
    }

    @WrapOperation(method = "transformCamera", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/Entity;pitch:F", opcode = Opcodes.GETFIELD))
    private float orbitPitch(Entity entity, Operation<Float> original) {
        return FreeLook.isActive() ? FreeLook.getPitch() : original.call(entity);
    }

    @WrapOperation(method = "transformCamera", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/Entity;lastPitch:F", opcode = Opcodes.GETFIELD))
    private float orbitLastPitch(Entity entity, Operation<Float> original) {
        return FreeLook.isActive() ? FreeLook.getPitch() : original.call(entity);
    }

    @ModifyVariable(method = "transformCamera", at = @At("STORE"), ordinal = 3)
    private double adjustLevel(double maxZoom) {
        if (BehindYouConfig.INSTANCE.isEnabled()) {
            return BehindYouClient.getLevel(maxZoom);
        } else {
            return maxZoom;
        }
    }
}
*///?}
