package org.polyfrost.polynametag.mixin.client;

//? if = 1.8.9 {
/*import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.polyfrost.polynametag.client.AdminNametags;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntityRenderer.class)
public abstract class Mixin_FixSneakingNametag {
    @ModifyExpressionValue(method = "renderNameTag(Lnet/minecraft/world/entity/LivingEntity;DDD)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;isSneaking()Z"))
    private boolean showCustomNametagWhilstSneaking(boolean original, @Local(argsOnly = true) LivingEntity entity) {
        return original && !AdminNametags.allowed(entity);
    }
}
*///?} else {
public abstract class Mixin_FixSneakingNametag {
}
//?}
