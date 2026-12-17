package org.polyfrost.polyplus.mixin.client;

//? if > 1.8.9 {
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.polyfrost.polyplus.client.PolyPlusBadge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.polyfrost.polyplus.client.titans.TitansHolograms;

//? if >= 1.21.4 {
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
//?}

//? if = 1.21.1 {
/*import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
*///?}

@Mixin(EntityRenderer.class)
public class MixinEntityRenderer {
    //? if >= 1.21.4 {
    @ModifyReturnValue(method = "getNameTag", at = @At("RETURN"))
    private Component polyplus$badgeNameTag(Component original, Entity entity) {
        if (original != null && entity instanceof AbstractClientPlayer player) {
            return PolyPlusBadge.decorate(original, player.getUUID());
        }
        return original;
    }
    //?} else {
    /*@ModifyVariable(method = "renderNameTag", at = @At("HEAD"), argsOnly = true)
    private Component polyplus$badgeNameTag(Component displayName, @Local(argsOnly = true, ordinal = 0) Entity entity) {
        if (!TitansHolograms.isRendering() && displayName != null && entity instanceof AbstractClientPlayer player) {
            return PolyPlusBadge.decorate(displayName, player.getUUID());
        }
        return displayName;
    }
    @WrapMethod(method = "renderNameTag")
    private void polyplus$hologram(Entity entity, Component name, PoseStack pose, MultiBufferSource buffers, int light, float delta, Operation<Void> original) {
        original.call(entity, name, pose, buffers, light, delta);
        if (TitansHolograms.isRendering() || !(entity instanceof AbstractClientPlayer) || entity.isInvisible()
            || !name.getString().equals(entity.getDisplayName().getString())) return;
        Component hologram = TitansHolograms.component(entity.getUUID());
        Component petName = TitansHolograms.petNameComponent(entity.getUUID());
        if (hologram == null && petName == null) return;
        TitansHolograms.enter();
        try {
            if (hologram != null) {
                pose.pushPose(); pose.translate(0, .29, 0);
                try { original.call(entity, hologram, pose, buffers, light, delta); } finally { pose.popPose(); }
            }
            if (petName != null) {
                pose.pushPose(); pose.translate(.35, -.38, 0);
                try { original.call(entity, petName, pose, buffers, light, delta); } finally { pose.popPose(); }
            }
        } finally { TitansHolograms.exit(); }
    }
    *///?}
}
//?} else {
/*import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.polyfrost.polyplus.client.titans.TitansHolograms;
import net.minecraft.client.render.entity.EntityRenderer;
import org.polyfrost.polyplus.client.titans.TitansRankBadges;
import net.minecraft.entity.Entity;
import org.polyfrost.polyplus.client.PolyPlusBadge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(EntityRenderer.class)
public class MixinEntityRenderer {
    @WrapMethod(method = "renderNameTag(Lnet/minecraft/entity/Entity;Ljava/lang/String;DDDI)V")
    private void polyplus$hologram(Entity entity, String name, double x, double y, double z, int maxDistance, Operation<Void> original) {
        original.call(entity, name, x, y, z, maxDistance);
        TitansHolograms.renderLegacy(entity, name, x, y, z, maxDistance);
    }
    @ModifyVariable(method = "renderNameTag(Lnet/minecraft/entity/Entity;Ljava/lang/String;DDDI)V", at = @At("HEAD"), argsOnly = true)
    private String polyplus$badgeNameTag(String name, @Local(argsOnly = true) Entity entity) {
        return TitansRankBadges.decorateLegacyNameTag(entity, name,
            PolyPlusBadge.badgesNameTag(entity, name) ? PolyPlusBadge.LEGACY_CHAR + name : name);
    }
}
*///?}
