package org.polyfrost.crosshair.mixin;

import net.minecraft.client.Minecraft;
import org.polyfrost.crosshair.render.CrosshairRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if >=1.21 {
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
//? if >=26.2 {
import net.minecraft.client.gui.Hud;
//?} else {
/*import net.minecraft.client.gui.Gui;
*///?}
//? if >=26.2 {
@Mixin(Hud.class)
//?} else {
/*@Mixin(Gui.class)
*///?}
public class HiddenGuiCrosshairMixin {
    @Inject(
        //? if >=26.1 {
        method = "extractRenderState",
        //?} else {
        /*method = "render",
        *///?}
        at = @At("TAIL"))
    private void badlion$hiddenCrosshair(GuiGraphicsExtractor graphics, DeltaTracker tracker, CallbackInfo ci) {
        //? if >=26.2 {
        if (!Minecraft.getInstance().gui.hud.isHidden()) return;
        //?} else {
        /*if (!Minecraft.getInstance().options.hideGui) return;
        *///?}
        CrosshairRenderer.INSTANCE.renderWithHiddenGui(graphics);
    }
}
//?} else {
/*import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Window;

@Mixin(GameRenderer.class)
public class HiddenGuiCrosshairMixin {
    @Inject(method = "render(FJ)V", at = @At(value = "FIELD", target = "Lnet/minecraft/client/options/GameOptions;hideGui:Z"))
    private void badlion$hiddenCrosshair(float partial, long deadline, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.options.hideGui || mc.world == null || mc.screen != null) return;
        mc.gameRenderer.setupGuiState();
        CrosshairRenderer.INSTANCE.renderWithHiddenGui(new Window(mc));
    }
}
*///?}
