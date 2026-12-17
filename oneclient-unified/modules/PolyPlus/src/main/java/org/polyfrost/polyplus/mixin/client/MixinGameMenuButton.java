package org.polyfrost.polyplus.mixin.client;

import org.polyfrost.polyplus.client.gui.GameMenuColors;
import org.polyfrost.polyplus.client.gui.MenuPanorama;
import org.polyfrost.polyplus.client.utils.ClientPlatform;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

//? if > 1.8.9 {
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.network.chat.contents.TranslatableContents;

//? if >= 26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else {
/*import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.GuiGraphics;
*///?}
//? if < 1.21.11
//import net.minecraft.resources.ResourceLocation;
//? if >= 1.21.10 && < 1.21.11
//import com.mojang.blaze3d.pipeline.RenderPipeline;

@Mixin(AbstractButton.class)
public abstract class MixinGameMenuButton {
    //? if >= 26.1 {
    @Inject(method = "extractDefaultSprite", at = @At("HEAD"), cancellable = true)
    private void polyplus$styledSprite(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (polyplus$drawMenuButton(graphics)) ci.cancel();
    }
    //?} elif >= 1.21.11 {
    /*@Inject(method = "renderDefaultSprite", at = @At("HEAD"), cancellable = true)
    private void polyplus$styledSprite(GuiGraphics graphics, CallbackInfo ci) {
        if (polyplus$drawMenuButton(graphics)) ci.cancel();
    }
    *///?} elif >= 1.21.10 {
    /*@WrapOperation(method = "renderWidget", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/ResourceLocation;IIIII)V"))
    private void polyplus$styledSprite(GuiGraphics graphics, RenderPipeline pipeline, ResourceLocation texture,
        int x, int y, int width, int height, int tint, Operation<Void> original) {
        if (!polyplus$drawMenuButton(graphics)) original.call(graphics, pipeline, texture, x, y, width, height, tint);
    }
    *///?} else {
    /*@WrapOperation(method = "renderWidget", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V"))
    private void polyplus$styledSprite(GuiGraphics graphics, ResourceLocation texture,
        int x, int y, int width, int height, Operation<Void> original) {
        if (!polyplus$drawMenuButton(graphics)) original.call(graphics, texture, x, y, width, height);
    }
    *///?}

    @Unique
    //? if >= 26.1 {
    private boolean polyplus$drawMenuButton(GuiGraphicsExtractor graphics) {
    //?} else {
    /*private boolean polyplus$drawMenuButton(GuiGraphics graphics) {
    *///?}
        if (!((Object) this instanceof Button button)) return false;
        var screen = ClientPlatform.INSTANCE.currentScreen();
        boolean connecting = screen != null && MenuPanorama.connectionLayoutEnabled(screen);
        if (!(connecting || screen instanceof JoinMultiplayerScreen || screen instanceof PauseScreen)) return false;
        String key = button.getMessage().getContents() instanceof TranslatableContents contents ? contents.getKey() : "";
        var action = GameMenuColors.action(key);
        boolean highlighted = button.isHoveredOrFocused();
        int left = button.getX();
        int top = button.getY();
        int right = left + button.getWidth();
        int bottom = top + button.getHeight();
        int outline = connecting ? (highlighted ? 0xFF818181 : 0xFF414141) : GameMenuColors.outline(action, button.active, highlighted);
        int surface = connecting ? (highlighted ? 0xFF262626 : 0xFF141414) : GameMenuColors.surface(action, button.active, highlighted);
        graphics.fill(left, top, right, bottom, outline);
        graphics.fill(left + 1, top + 1, right - 1, bottom - 1, surface);
        return true;
    }
}
//?} else {
/*import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiElement;
import net.minecraft.client.gui.screen.menu.GameMenuScreen;
import net.minecraft.client.gui.screen.menu.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(ButtonWidget.class)
public abstract class MixinGameMenuButton {
    @Shadow protected boolean hovered;
    @Shadow protected int height;
    @Shadow public int id;

    @Inject(method = "render", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/widget/ButtonWidget;renderBackground(Lnet/minecraft/client/Minecraft;II)V"))
    private void polyplus$styledSprite(Minecraft client, int mouseX, int mouseY, CallbackInfo ci) {
        var screen = client.screen;
        boolean connecting = screen != null && MenuPanorama.connectionLayoutEnabled(screen);
        var action = GameMenuColors.Action.STANDARD;
        if (screen instanceof MultiplayerScreen) {
            if (id == 1) action = GameMenuColors.Action.PRIMARY;
            if (id == 2) action = GameMenuColors.Action.EXIT;
        } else if (screen instanceof GameMenuScreen) {
            if (id == 4) action = GameMenuColors.Action.PRIMARY;
            if (id == 1) action = GameMenuColors.Action.EXIT;
        } else if (!connecting) {
            return;
        }
        var button = (ButtonWidget) (Object) this;
        int right = button.x + button.getWidth();
        int bottom = button.y + height;
        int outline = connecting ? (hovered ? 0xFF818181 : 0xFF414141) : GameMenuColors.outline(action, button.active, hovered);
        int surface = connecting ? (hovered ? 0xFF262626 : 0xFF141414) : GameMenuColors.surface(action, button.active, hovered);
        GuiElement.fill(button.x, button.y, right, bottom, outline);
        GuiElement.fill(button.x + 1, button.y + 1, right - 1, bottom - 1, surface);
    }
}
*///?}
