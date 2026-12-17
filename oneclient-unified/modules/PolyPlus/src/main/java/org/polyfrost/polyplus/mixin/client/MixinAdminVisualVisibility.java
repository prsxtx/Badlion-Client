package org.polyfrost.polyplus.mixin.client;
import org.polyfrost.polyplus.client.admin.visual.VisualModels;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//? if > 1.8.9 {
import net.minecraft.world.entity.Entity;
//?} else {
/*import net.minecraft.entity.Entity;
*///?}
/** True sight applies only inside the owned extra model pass; entity flags never change. */
@Mixin(Entity.class)
public class MixinAdminVisualVisibility {
    @Inject(method="isInvisible",at=@At("HEAD"),cancellable=true)
    private void badlion$visualModelVisibility(CallbackInfoReturnable<Boolean> ci) {
        if(VisualModels.getCapturing())ci.setReturnValue(false);
    }
}
