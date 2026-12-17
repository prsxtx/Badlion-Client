package org.polyfrost.oneconfig.internal.mixin.compat.toggle;

import org.polyfrost.oneconfig.api.ui.v1.ModToggles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "dev.tr7zw.skinlayers.SkinUtil", remap = false)
public class Mixin_Toggle_SkinLayers {
    @Inject(
        method = {
            "setup3dLayers()Z",
            "setup3dLayers(Lnet/minecraft/class_742;Ldev/tr7zw/skinlayers/accessor/PlayerSettings;Z)Z",
            "setup3dLayers(Lnet/minecraft/class_11890;Ldev/tr7zw/skinlayers/accessor/PlayerSettings;Z)Z",
            "setup3dLayers(Lnet/minecraft/world/entity/Avatar;Ldev/tr7zw/skinlayers/accessor/PlayerSettings;Z)Z",
            "setup3dLayers(Lcom/mojang/authlib/GameProfile;Ldev/tr7zw/skinlayers/accessor/SkullSettings;)Z",
            "setup3dLayers(Lnet/minecraft/class_2960;Ldev/tr7zw/skinlayers/accessor/SkullSettings;)Z",
            "setup3dLayers(Lnet/minecraft/resources/Identifier;Ldev/tr7zw/skinlayers/accessor/SkullSettings;)Z"
        },
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private static void oneconfig$vanillaLayers(CallbackInfoReturnable<Boolean> cir) {
        if (!ModToggles.isEnabled("skinlayers3d")) cir.setReturnValue(false);
    }
}
