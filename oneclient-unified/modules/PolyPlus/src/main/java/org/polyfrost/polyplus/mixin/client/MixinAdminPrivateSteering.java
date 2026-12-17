/* RotationManager velocity correction, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.mixin.client;
import net.minecraft.client.Minecraft;
import kotlin.Pair;
import org.polyfrost.polyplus.client.admin.AdminTpAura;
import org.polyfrost.polyplus.client.admin.AdminScaffold;
import org.polyfrost.polyplus.client.admin.TpAuraOptions;
import org.polyfrost.polyplus.client.admin.aiming.AimRotation;
import org.polyfrost.polyplus.client.admin.aiming.PrivateSteering;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
//? if > 1.8.9 {
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
//?} else {
/*import net.minecraft.entity.Entity;
*///?}
@Mixin(Entity.class)
public class MixinAdminPrivateSteering {
    @Unique private AimRotation badlion$managed() {
        if((Object)this!=Minecraft.getInstance().player)return null;
        return AdminTpAura.INSTANCE.active()?AdminTpAura.INSTANCE.rotation():AdminScaffold.INSTANCE.rotation();
    }
    //? if > 1.8.9 {
    @WrapOperation(method="moveRelative",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/Entity;getInputVector(Lnet/minecraft/world/phys/Vec3;FF)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 badlion$steer(Vec3 input,float speed,float yaw,Operation<Vec3> original) {
        AimRotation rotation=badlion$managed();if(rotation==null)return original.call(input,speed,yaw);
        String mode=AdminTpAura.INSTANCE.active()?TpAuraOptions.INSTANCE.snapshot().getRotations().getMovementCorrection():AdminScaffold.INSTANCE.correction();
        if(mode.equals("Off"))return original.call(input,speed,yaw);
        if(mode.equals("Silent")) {
            Pair<Double,Double> keys=PrivateSteering.silent(input.x,input.z,yaw,rotation.getYaw());
            input=new Vec3(keys.getFirst(),input.y,keys.getSecond());
        }
        return original.call(input,speed,rotation.getYaw());
    }
    //?} else {
    /*@WrapMethod(method="updateVelocity")
    private void badlion$legacySteer(float strafe,float forward,float speed,Operation<Void> original) {
        AimRotation rotation=badlion$managed();
        String mode=rotation==null?"Off":(AdminTpAura.INSTANCE.active()?TpAuraOptions.INSTANCE.snapshot().getRotations().getMovementCorrection():AdminScaffold.INSTANCE.correction());
        if(mode.equals("Off")){original.call(strafe,forward,speed);return;}
        Entity entity=(Entity)(Object)this;float yaw=entity.yaw;
        if(mode.equals("Silent")) {
            Pair<Double,Double> keys=PrivateSteering.silent(strafe,forward,yaw,rotation.getYaw());
            strafe=keys.getFirst().floatValue();forward=keys.getSecond().floatValue();
        }
        entity.yaw=rotation.getYaw();
        try{original.call(strafe,forward,speed);}finally{entity.yaw=yaw;}
    }
    *///?}
}
