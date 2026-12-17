package org.polyfrost.polyplus.mixin.client;

import net.minecraft.client.Minecraft;
import org.polyfrost.polyplus.client.ClientBranding;
import org.polyfrost.polyplus.client.features.LocalCombat;
import org.polyfrost.polyplus.client.gui.MenuPanorama;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.polyfrost.polyplus.client.titans.TitansComfort;
import org.polyfrost.polyplus.client.titans.TitansSprays;
import org.polyfrost.polyplus.client.titans.TitansQuality;
//? if > 1.8.9
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//? if > 1.8.9 && < 26.3 {
/*import org.lwjgl.glfw.GLFW;
*///?}

//? if = 1.8.9 {
/*import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.options.GameOptions;
import org.polyfrost.polyplus.PolyPlusEntrypoint;
*///?}

@Mixin(value = Minecraft.class, priority = 1500)
public class MixinMinecraft {
    //? if > 1.8.9 {
    @Shadow public int missTime;

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void badlion$protectAttack(CallbackInfoReturnable<Boolean> ci) {
        if (TitansSprays.attack() || TitansComfort.protectTool()) {
            ci.setReturnValue(false);
            return;
        }
        if (missTime > 0 && LocalCombat.removeMissDelay()) missTime = 0;
        if (missTime == 0 && LocalCombat.extendedAttack()) ci.setReturnValue(false);
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void badlion$protectMining(boolean down, CallbackInfo ci) { if (down && (TitansSprays.blockAttack() || TitansComfort.protectTool())) ci.cancel(); }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void badlion$protectUse(CallbackInfo ci) { if (TitansSprays.use() || TitansComfort.protectTool()) ci.cancel(); }

    @Inject(method = "runTick", at = @At("HEAD"))
    private void polyplus$beginMenuBackdropFrame(boolean renderLevel, CallbackInfo ci) {
        //? if < 26.3 {
        /*// Poll on the window thread before a slow frame consumes queued inputs.
        Minecraft client = (Minecraft) (Object) this;
        if (renderLevel && client.player != null && client.isWindowActive()
                && TitansQuality.INSTANCE.inputCatchUp() && GLFW.glfwGetCurrentContext() != 0L) {
            GLFW.glfwPollEvents();
        }
        *///?}
        ClientBranding.update();
        MenuPanorama.beginPass();
    }
    //?} else {
    /*@Shadow private int attackCooldown;

    @Inject(method = "runGame", at = @At("HEAD"))
    private void polyplus$beginMenuBackdropFrame(CallbackInfo ci) {
        ClientBranding.update();
        MenuPanorama.beginPass();
    }

    @Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
    private void badlion$protectAttack(CallbackInfo ci) {
        if (TitansSprays.attack() || TitansComfort.protectTool()) {
            ci.cancel();
            return;
        }
        if (attackCooldown > 0 && LocalCombat.removeMissDelay()) attackCooldown = 0;
        if (attackCooldown == 0 && LocalCombat.extendedAttack()) ci.cancel();
    }

    @Inject(method = "doUse", at = @At("HEAD"), cancellable = true)
    private void badlion$protectUse(CallbackInfo ci) { if (TitansSprays.use() || TitansComfort.protectTool()) ci.cancel(); }

    @Inject(method = "handleMouseDown", at = @At("HEAD"), cancellable = true)
    private void badlion$protectMining(boolean down, CallbackInfo ci) { if (down && (TitansSprays.blockAttack() || TitansComfort.protectTool())) ci.cancel(); }

    @ModifyExpressionValue(method = "tick", at = @At(value = "CONSTANT", args = "intValue=59"))
    private int polyplus$hideScreenKey(int key) {
        return PolyPlusEntrypoint.remap(PolyPlusEntrypoint.hideScreen, key);
    }

    @ModifyExpressionValue(method = "tick", at = @At(value = "CONSTANT", args = "intValue=61"))
    private int polyplus$customDebugKey(int key) {
        return PolyPlusEntrypoint.remap(PolyPlusEntrypoint.customDebug, key);
    }

    @ModifyExpressionValue(method = "tick", at = @At(value = "CONSTANT", args = "intValue=62"))
    private int polyplus$clearShadersKey(int key) {
        return PolyPlusEntrypoint.remap(PolyPlusEntrypoint.clearShaders, key);
    }

    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screen/Screen;isControlDown()Z"))
    private boolean polyplus$dropStackModifier(boolean controlDown) {
        return controlDown || GameOptions.isPressed(PolyPlusEntrypoint.dropModifier);
    }
    *///?}
}
