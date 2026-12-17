package org.polyfrost.polyplus.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

//? if > 1.8.9 {
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import org.spongepowered.asm.mixin.Shadow;
//? if >= 26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Final;
//?} else {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}
//? if >= 1.21.11 {
import net.minecraft.resources.Identifier;
//?} else {
/*import net.minecraft.resources.ResourceLocation;
*///?}
//? if >= 1.21.10 {
import net.minecraft.client.renderer.RenderPipelines;
//?}

@Mixin(AbstractContainerScreen.class)
public abstract class MixinInventoryBrand {
    @Shadow protected int leftPos;
    @Shadow protected int topPos;
    @Shadow
    //? if >= 26.1
    @Final
    protected int imageWidth;
    //? if >= 1.21.11 {
    @Unique private static final Identifier POLYPLUS$INVENTORY_BRAND =
        Identifier.fromNamespaceAndPath("polyplus", "mainmenu/reference/connection-logo.png");
    //?} else {
    /*@Unique private static final ResourceLocation POLYPLUS$INVENTORY_BRAND =
        ResourceLocation.fromNamespaceAndPath("polyplus", "mainmenu/reference/connection-logo.png");
    *///?}

    @Inject(
        //? if >= 26.1 {
        method = "extractContents",
        //?} elif >= 1.21.10 {
        /*method = "renderContents",
        *///?} else {
        /*method = "render",
        *///?}
        at = @At("TAIL")
    )
    private void polyplus$drawInventoryBrand(
        //? if >= 26.1 {
        GuiGraphicsExtractor graphics,
        //?} else {
        /*GuiGraphics graphics,
        *///?}
        int mouseX, int mouseY, float delta, CallbackInfo ci
    ) {
        if (!((Object) this instanceof InventoryScreen)) return;
        int x = leftPos + (imageWidth - 106) / 2;
        int y = topPos - 29;
        //? if >= 1.21.10 {
        graphics.blit(RenderPipelines.GUI_TEXTURED, POLYPLUS$INVENTORY_BRAND, x, y, 0f, 0f,
            106, 24, 106, 24);
        //?} else {
        /*graphics.blit(POLYPLUS$INVENTORY_BRAND, x, y, 0f, 0f, 106, 24, 106, 24);
        *///?}
    }
}
//?} else {
/*import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiElement;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screen.game.inventory.InventoryMenuScreen;
import net.minecraft.client.gui.screen.game.inventory.SurvivalInventoryScreen;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.resource.Identifier;

@Mixin(InventoryMenuScreen.class)
public abstract class MixinInventoryBrand {
    @Unique private static final Identifier POLYPLUS$INVENTORY_BRAND =
        new Identifier("polyplus", "mainmenu/reference/connection-logo.png");

    @Inject(method = "render(IIF)V", at = @At("TAIL"))
    private void polyplus$drawInventoryBrand(int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (!((Object) this instanceof SurvivalInventoryScreen)) return;
        Screen screen = (Screen) (Object) this;
        int x = (screen.width - 106) / 2;
        int y = (screen.height - 166) / 2 - 29;
        Minecraft.getInstance().getTextureManager().bind(POLYPLUS$INVENTORY_BRAND);
        GlStateManager.enableBlend();
        GlStateManager.blendFuncSeparate(770, 771, 1, 0);
        GlStateManager.color4f(1f, 1f, 1f, 1f);
        GuiElement.drawTexture(x, y, 0f, 0f, 106, 24, 106, 24, 106, 24);
        GlStateManager.disableBlend();
    }
}
*///?}
