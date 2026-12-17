/* RotationManager jump impulse correction, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.mixin.client;
import net.minecraft.client.Minecraft;
import org.polyfrost.polyplus.client.admin.AdminTpAura;
import org.polyfrost.polyplus.client.admin.AdminScaffold;
import org.polyfrost.polyplus.client.admin.TpAuraOptions;
import org.polyfrost.polyplus.client.admin.aiming.AimRotation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
//? if > 1.8.9 {
import net.minecraft.world.entity.LivingEntity;
//?} else {
/*import net.minecraft.entity.living.LivingEntity;
*///?}
@Mixin(LivingEntity.class)
public class MixinAdminPrivateJump {
    @Unique private float badlion$jumpYaw(float original) {
        if((Object)this!=Minecraft.getInstance().player)return original;
        AimRotation rotation=AdminTpAura.INSTANCE.active()?AdminTpAura.INSTANCE.rotation():AdminScaffold.INSTANCE.rotation();
        if(rotation==null)return original;
        String mode=AdminTpAura.INSTANCE.active()?TpAuraOptions.INSTANCE.snapshot().getRotations().getMovementCorrection():AdminScaffold.INSTANCE.correction();
        return mode.equals("Off")?original:rotation.getYaw();
    }
    //? if > 1.8.9 {
    @ModifyExpressionValue(method="jumpFromGround",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/LivingEntity;getYRot()F"))
    //?} else {
    /*@ModifyExpressionValue(method="jump",at=@At(value="FIELD",target="Lnet/minecraft/entity/living/LivingEntity;yaw:F"))
    *///?}
    private float badlion$jump(float original){return badlion$jumpYaw(original);}
}
