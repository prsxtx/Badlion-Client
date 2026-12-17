//~ identifier
package org.polyfrost.polyplus.mixin.compat.waveycapes;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

//? if >= 1.21.11 {
import net.minecraft.resources.Identifier;
//?}

//? if >= 1.21.10 {
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.ClientAsset;
import org.polyfrost.polyplus.PolyPlusConstants;
import org.polyfrost.polyplus.client.cosmetics.render.AvatarCosmeticRenderAccess;
import org.polyfrost.polyplus.client.cosmetics.render.CosmeticAppearance;
import org.polyfrost.polyplus.client.gui.preview.PlayerPreviewRenderer;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//?}

//? if = 1.21.10 {
/*import net.minecraft.resources.Identifier;
*///?}

@Pseudo
@Mixin(targets = "dev.tr7zw.transition.mc.entitywrapper.PlayerWrapper", remap = false)
public abstract class MixinPlayerWrapper {
    //? if >= 1.21.10 {
    @Shadow(remap = false)
    public abstract AvatarRenderState getRenderState();

    @Inject(method = "getCapeTexture", at = @At("HEAD"), cancellable = true, remap = false, require = 0, expect = 0)
    private void polyplus$useRenderedCape(CallbackInfoReturnable<Identifier> callback) {
        if (PlayerPreviewRenderer.isRenderingPreview()) {
            callback.setReturnValue((Identifier) PlayerPreviewRenderer.previewCapeOverride());
            return;
        }

        // WaveyCapes uses the entity's unmodified skin for the texture in its world render path.
        AvatarRenderState state = getRenderState();
        ClientAsset.Texture cape = state.skin == null ? null : state.skin.cape();
        if (cape != null && PolyPlusConstants.ID.equals(cape.texturePath().getNamespace())) {
            callback.setReturnValue(cape.texturePath());
        } else if (state instanceof AvatarCosmeticRenderAccess access) {
            CosmeticAppearance appearance = access.polyplus$cosmeticAppearance();
            if (appearance != null && !appearance.getCloth().isEmpty()) {
                callback.setReturnValue(null);
            }
        }
    }
    //?}
}
