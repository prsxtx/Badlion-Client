package org.polyfrost.polyplus.mixin.client;
import org.spongepowered.asm.mixin.Mixin;
//? if >= 1.21.10 {
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
@Mixin(EntityRenderDispatcher.class)
public class MixinAdminModelOutline {}
//?} elif > 1.8.9 {
/*import net.minecraft.client.renderer.LevelRenderer;
import com.mojang.blaze3d.pipeline.RenderTarget;
import org.polyfrost.polyplus.client.admin.backtrack.ModernModelOutline;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(LevelRenderer.class)
public class MixinAdminModelOutline {
    @Inject(method="entityTarget",at=@At("HEAD"),cancellable=true)
    private void badlion$privateMask(CallbackInfoReturnable<RenderTarget> ci) {
        RenderTarget target=ModernModelOutline.getTarget();
        if(target!=null)ci.setReturnValue(target);
    }
}
*///?} else {
/*import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.entity.living.LivingEntity;
import org.polyfrost.polyplus.client.admin.backtrack.LegacyModelOutline;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(LivingEntityRenderer.class)
public class MixinAdminModelOutline {
    @Inject(method="setupSolidState",at=@At("RETURN"))
    private void badlion$privateColor(LivingEntity entity,CallbackInfoReturnable<Boolean> ci) {
        Integer color=LegacyModelOutline.getColor();
        if(color!=null)GlStateManager.color4f((color>>>16&255)/255f,(color>>>8&255)/255f,(color&255)/255f,(color>>>24)/255f);
    }
}
*///?}
