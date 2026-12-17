package org.polyfrost.polyplus.mixin.client;

import org.polyfrost.polyplus.client.features.MlgCobwebHelper;
import org.polyfrost.polyplus.client.features.AdminCombatHud;
import org.polyfrost.polyplus.client.features.PerformanceHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

//? if >=26.2 {
import net.minecraft.client.gui.Hud;
//?} elif >1.8.9 {
/*import net.minecraft.client.gui.Gui;
*///?} else {
/*import net.minecraft.client.gui.GameGui;
*///?}
//? if >1.8.9 {
import net.minecraft.client.DeltaTracker;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}
//?}

//? if >=26.2 {
@Mixin(Hud.class)
//?} elif >1.8.9 {
/*@Mixin(Gui.class)
*///?} else {
/*@Mixin(GameGui.class)
*///?}
public class MixinMlgHud {
    //? if >=26.1 {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    //?} else {
    /*@Inject(method = "render", at = @At("TAIL"))
    *///?}
    //? if >=26.1 {
    private void badlion$renderMlg(GuiGraphicsExtractor graphics, DeltaTracker tracker, CallbackInfo ci) {
        MlgCobwebHelper.renderHud(graphics);
        AdminCombatHud.renderHud(graphics);
        PerformanceHud.render(graphics);
    }
    //?} elif >1.8.9 {
    /*private void badlion$renderMlg(GuiGraphics graphics, DeltaTracker tracker, CallbackInfo ci) {
        MlgCobwebHelper.renderHud(graphics);
        AdminCombatHud.renderHud(graphics);
        PerformanceHud.render(graphics);
    }
    *///?} else {
    /*private void badlion$renderMlg(float partialTicks, CallbackInfo ci) {
        MlgCobwebHelper.renderHud();
        AdminCombatHud.renderHud();
        PerformanceHud.render();
    }
    *///?}
}
