package org.polyfrost.polyplus.mixin.client;
import net.minecraft.client.Minecraft;
import org.polyfrost.polyplus.client.admin.AdminScaffold;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
//? if > 1.8.9 {
import net.minecraft.world.entity.player.Player;
@Mixin(Player.class)
public class MixinAdminScaffoldSafeWalk {
    @Inject(method="isStayingOnGroundSurface",at=@At("HEAD"),cancellable=true)
    private void badlion$safeWalk(CallbackInfoReturnable<Boolean> ci) {
        if((Object)this==Minecraft.getInstance().player&&AdminScaffold.safeWalk())ci.setReturnValue(true);
    }
}
//?} else {
/*import net.minecraft.entity.Entity;
@Mixin(Entity.class)
public class MixinAdminScaffoldSafeWalk {
    @ModifyExpressionValue(method="move",at=@At(value="INVOKE",target="Lnet/minecraft/entity/Entity;isSneaking()Z"))
    private boolean badlion$safeWalk(boolean original) {
        return original||((Object)this==Minecraft.getInstance().player&&AdminScaffold.safeWalk());
    }
}
*///?}
