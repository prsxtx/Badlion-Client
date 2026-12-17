package org.polyfrost.polynametag.mixin.client;

//? if > 1.8.9 {
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.polyfrost.polynametag.client.AdminNametags;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityRenderer.class)
public abstract class Mixin_AdminSneakEntity {
    @ModifyExpressionValue(method = /*? if >= 1.21.4 {*/ "extractRenderState" /*?} else {*/ /*"renderNameTag" *//*?}*/,
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;isDiscrete()Z"))
    private boolean badlion$normalNameVisibility(boolean original, @Local(argsOnly = true) Entity entity) {
        return original && !AdminNametags.allowed(entity);
    }
}
//?}
