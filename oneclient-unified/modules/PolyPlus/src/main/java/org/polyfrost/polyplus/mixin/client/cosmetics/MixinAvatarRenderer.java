package org.polyfrost.polyplus.mixin.client.cosmetics;

import org.oneclient.unified.runtime.UnifiedPlatform;

//? if > 1.8.9 {
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import org.polyfrost.polyplus.client.cosmetics.render.CosmeticRenderLayer;
import org.polyfrost.polyplus.client.emotes.effects.EmoteEffectRenderLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

//? if >= 1.21.11 {
import net.minecraft.client.model.player.PlayerModel;
//?}

//? if >= 1.21.10 {
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.polyfrost.polyplus.client.cosmetics.render.PreviewCapeLayer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.network.chat.Component;
import org.polyfrost.polyplus.client.titans.TitansHolograms;
import org.polyfrost.polyplus.client.cosmetics.render.AvatarCosmeticRenderAccess;
//? if >= 26 {
import net.minecraft.client.renderer.state.level.CameraRenderState;
//?} else {
/*import net.minecraft.client.renderer.state.CameraRenderState;
*///?}
//?}

//? if >= 1.21.4 {
import org.polyfrost.polyplus.client.cosmetics.access.AvatarEmoteRenderAccess;
import org.polyfrost.polyplus.client.cosmetics.access.PlayerEmotesAccess;
import org.polyfrost.polyplus.client.emotes.playback.EmoteController;
//?}

//? if < 1.21.11 {
/*import net.minecraft.client.model.PlayerModel;
*///?}

//? if >= 1.21.4 && < 1.21.10 {
/*import net.minecraft.client.renderer.entity.state.PlayerRenderState;
*///?}

//? if < 1.21.10 {
/*import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
*///?}

//? if >= 1.21.10 {
@Mixin(AvatarRenderer.class)
//?} else {
/*@Mixin(PlayerRenderer.class)
*///?}
public class MixinAvatarRenderer {
    //? if >= 1.21.10 {
    //? if >= 26 {
    @Inject(method = "submitNameDisplay(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V", at = @At("TAIL"))
    //?} else {
    /*@Inject(method = "submitNameTag(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V", at = @At("TAIL"))
    *///?}
    private void polyplus$hologram(AvatarRenderState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
        if (state.nameTag == null || state.nameTagAttachment == null || state.isInvisible) return;
        Component text = TitansHolograms.forEntityId(state.id);
        if (text != null) collector.submitNameTag(pose, state.nameTagAttachment.add(0, .29 + (state.scoreText == null ? 0 : .25875), 0),
            state.showExtraEars ? -10 : 0, text, !state.isDiscrete, state.lightCoords,
            //? if < 26.2
            //state.distanceToCameraSq,
            camera);
        Component petName = TitansHolograms.petNameForEntity(state.id);
        if (petName != null) collector.submitNameTag(pose, state.nameTagAttachment.add(.35, -.38, 0),
            0, petName, !state.isDiscrete, state.lightCoords,
            //? if < 26.2
            //state.distanceToCameraSq,
            camera);
    }
    //?}
    @Inject(method = "<init>", at = @At("RETURN"))
    private void polyplus$addEffectLayer(EntityRendererProvider.Context context, boolean slimSteve, CallbackInfo ci) {
        LivingEntityRendererInvoker invoker = (LivingEntityRendererInvoker) this;

        //? if >= 1.21.10 {
        @SuppressWarnings("unchecked")
        RenderLayerParent<AvatarRenderState, PlayerModel> parent =
            (RenderLayerParent<AvatarRenderState, PlayerModel>) this;
        //?} elif >= 1.21.4 {
        /*@SuppressWarnings("unchecked")
        RenderLayerParent<PlayerRenderState, PlayerModel> parent =
            (RenderLayerParent<PlayerRenderState, PlayerModel>) this;
        *///?} else {
        /*@SuppressWarnings("unchecked")
        RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent =
            (RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>>) this;
        *///?}

        invoker.polyplus$invokeAddLayer(new EmoteEffectRenderLayer(parent));
        invoker.polyplus$invokeAddLayer(new CosmeticRenderLayer(parent));

        //? if >= 1.21.10 {
        if (UnifiedPlatform.loader().isModLoaded("waveycapes")) {
            invoker.polyplus$layers().add(
                new PreviewCapeLayer(parent, context.getModelSet(), context.getEquipmentAssets()));
        }
        //?}
    }
//?}

    //? if >= 1.21.4 {
    //? if >= 1.21.10 {
    @Inject(
        method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
        at = @At("RETURN")
    )
    private void polyplus$bindEmoteState(Avatar entity, AvatarRenderState state, float partialTicks, CallbackInfo ci) {
        if (entity instanceof AbstractClientPlayer player) {
            CosmeticRenderLayer.extract(player, state);
        } else {
            ((AvatarCosmeticRenderAccess) state).polyplus$setCosmeticAppearance(null);
        }
    //?} else {
    /*@Inject(
        method = "extractRenderState(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/client/renderer/entity/state/PlayerRenderState;F)V",
        at = @At("RETURN")
    )
    private void polyplus$bindEmoteState(AbstractClientPlayer entity, PlayerRenderState state, float partialTicks, CallbackInfo ci) {
    *///?}
        if (!(state instanceof AvatarEmoteRenderAccess renderAccess)) {
            return;
        }

        EmoteController controller = entity instanceof PlayerEmotesAccess playerAccess
            ? playerAccess.polyplus$emoteController()
            : null;

        if (controller != null) {
            renderAccess.polyplus$bindEmoteController(controller);
        }
    }
    //?}
//? if > 1.8.9
}

//? if = 1.8.9 {
/*import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.render.entity.PlayerRenderer;
import org.polyfrost.polyplus.client.cosmetics.render.CosmeticRenderLayer;
import org.polyfrost.polyplus.client.emotes.effects.EmoteEffectRenderLayer;
import org.polyfrost.polyplus.client.emotes.playback.ModelPoseApplicator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerRenderer.class)
public class MixinAvatarRenderer {
    @Inject(method = "<init>(Lnet/minecraft/client/render/entity/EntityRenderDispatcher;Z)V", at = @At("RETURN"))
    private void polyplus$addCosmeticLayer(EntityRenderDispatcher dispatcher, boolean thinArms, CallbackInfo ci) {
        LivingEntityRendererInvoker invoker = (LivingEntityRendererInvoker) this;
        invoker.polyplus$invokeAddLayer(new EmoteEffectRenderLayer((PlayerRenderer) (Object) this));
        invoker.polyplus$invokeAddLayer(new CosmeticRenderLayer((PlayerRenderer) (Object) this));
    }

    @Inject(method = {"renderRightArm", "renderLeftArm"}, at = @At("HEAD"))
    private void polyplus$enterFirstPersonHand(CallbackInfo ci) {
        ModelPoseApplicator.firstPersonHand = true;
    }

    @Inject(method = {"renderRightArm", "renderLeftArm"}, at = @At("RETURN"))
    private void polyplus$exitFirstPersonHand(CallbackInfo ci) {
        ModelPoseApplicator.firstPersonHand = false;
    }
}
*///?}
