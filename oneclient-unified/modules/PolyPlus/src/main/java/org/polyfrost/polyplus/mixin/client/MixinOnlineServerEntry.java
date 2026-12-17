package org.polyfrost.polyplus.mixin.client;

//? if > 1.8.9 {
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
//? if < 1.21.10 {
/*import com.llamalad7.mixinextras.sugar.Local;
*///?}
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.network.chat.Component;
import org.polyfrost.polyplus.client.featured.BacServerBadge;
import org.polyfrost.polyplus.client.featured.FeaturedServerEntryAccess;
import org.polyfrost.polyplus.client.featured.FeaturedServerListAccess;
import org.polyfrost.polyplus.client.featured.FeaturedServerRowRegistry;
import org.polyfrost.polyplus.client.featured.FeaturedServerVanillaRenderer;
import org.polyfrost.polyplus.client.featured.FeaturedServers;
import org.polyfrost.polyplus.mixin.client.access.AbstractSelectionListAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

//? if >= 26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?}

//? if >= 1.21.10 {
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
//?}

//? if < 26.1 {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}

@Mixin(ServerSelectionList.OnlineServerEntry.class)
public abstract class MixinOnlineServerEntry implements FeaturedServerEntryAccess {
    @Unique private FeaturedServerRowRegistry.Row polyplus$row;

    @Override
    public FeaturedServerRowRegistry.Row polyplus$featuredRow() {
        return polyplus$row;
    }

    @Override
    public void polyplus$setFeaturedRow(FeaturedServerRowRegistry.Row row) {
        polyplus$row = row;
    }

    //? if < 1.21.10 {
    /*@Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void polyplus$beforeRender(
        GuiGraphics graphics, int index, int top, int left, int width, int height,
        int mouseX, int mouseY, boolean hovered, float tickDelta, CallbackInfo ci
    ) {
        var row = FeaturedServerRowRegistry.get(this);
        if (row == null || !row.header()) {
            FeaturedServerVanillaRenderer.serverCard(graphics, left, top, width, height, hovered);
        }
        if (row == null) return;
        FeaturedServerVanillaRenderer.before(graphics, row, left, top, width, height);
        if (row.header()) ci.cancel();
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void polyplus$afterRender(
        GuiGraphics graphics, int index, int top, int left, int width, int height,
        int mouseX, int mouseY, boolean hovered, float tickDelta, CallbackInfo ci
    ) {
        var row = FeaturedServerRowRegistry.get(this);
        if (row == null || !row.header()) {
            var self = (ServerSelectionList.OnlineServerEntry) (Object) this;
            BacServerBadge.draw(graphics, self.getServerData(), left, top, width);
        }
        if (row != null) FeaturedServerVanillaRenderer.after(graphics, row, mouseX, mouseY);
    }

    @ModifyArg(method = "render", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)I"), index = 1)
    private String polyplus$fitBacServerName(String name, @Local(argsOnly = true, ordinal = 3) int width) {
        var self = (ServerSelectionList.OnlineServerEntry) (Object) this;
        return BacServerBadge.fitName(self.getServerData(), name, width);
    }

    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private boolean polyplus$hideVanillaControls(boolean hovered) {
        var row = FeaturedServerRowRegistry.get(this);
        return (row == null || !row.header()) && hovered;
    }

    @ModifyExpressionValue(
        method = "render",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ServerList;size()I")
    )
    private int polyplus$includePromotedControls(int savedServerCount) {
        return controlServerCount(savedServerCount);
    }
    *///?} elif < 26.1 {
    /*@Inject(method = "renderContent", at = @At("HEAD"), cancellable = true)
    private void polyplus$beforeRender(
        GuiGraphics graphics, int mouseX, int mouseY, boolean hovered, float tickDelta, CallbackInfo ci
    ) {
        var self = (ServerSelectionList.OnlineServerEntry) (Object) this;
        var row = FeaturedServerRowRegistry.get(this);
        if (row == null || !row.header()) {
            FeaturedServerVanillaRenderer.serverCard(graphics, self.getX(), self.getY(), self.getWidth(), self.getHeight(), hovered);
        }
        if (row == null) return;
        FeaturedServerVanillaRenderer.before(graphics, row, self.getX(), self.getY(), self.getWidth(), self.getHeight());
        if (row.header()) ci.cancel();
    }

    @Inject(method = "renderContent", at = @At("RETURN"))
    private void polyplus$afterRender(
        GuiGraphics graphics, int mouseX, int mouseY, boolean hovered, float tickDelta, CallbackInfo ci
    ) {
        var row = FeaturedServerRowRegistry.get(this);
        if (row == null || !row.header()) {
            var self = (ServerSelectionList.OnlineServerEntry) (Object) this;
            BacServerBadge.draw(graphics, self.getServerData(), self.getX(), self.getY(), self.getWidth());
        }
        if (row != null) FeaturedServerVanillaRenderer.after(graphics, row, mouseX, mouseY);
    }

    @ModifyArg(method = "renderContent", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;III)V"), index = 1)
    private String polyplus$fitBacServerName(String name) {
        var self = (ServerSelectionList.OnlineServerEntry) (Object) this;
        return BacServerBadge.fitName(self.getServerData(), name, self.getWidth());
    }

    @ModifyVariable(method = "renderContent", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private boolean polyplus$hideVanillaControls(boolean hovered) {
        var row = FeaturedServerRowRegistry.get(this);
        return (row == null || !row.header()) && hovered;
    }

    @ModifyExpressionValue(
        method = "renderContent",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ServerList;size()I")
    )
    private int polyplus$includePromotedControls(int savedServerCount) {
        return controlServerCount(savedServerCount);
    }
    *///?} else {
    @Inject(method = "extractContent", at = @At("HEAD"), cancellable = true)
    private void polyplus$beforeRender(
        GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float tickDelta, CallbackInfo ci
    ) {
        var self = (ServerSelectionList.OnlineServerEntry) (Object) this;
        var row = FeaturedServerRowRegistry.get(this);
        if (row == null || !row.header()) {
            FeaturedServerVanillaRenderer.serverCard(graphics, self.getX(), self.getY(), self.getWidth(), self.getHeight(), hovered);
        }
        if (row == null) return;
        FeaturedServerVanillaRenderer.before(graphics, row, self.getX(), self.getY(), self.getWidth(), self.getHeight());
        if (row.header()) ci.cancel();
    }

    @Inject(method = "extractContent", at = @At("RETURN"))
    private void polyplus$afterRender(
        GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float tickDelta, CallbackInfo ci
    ) {
        var row = FeaturedServerRowRegistry.get(this);
        if (row == null || !row.header()) {
            var self = (ServerSelectionList.OnlineServerEntry) (Object) this;
            BacServerBadge.draw(graphics, self.getServerData(), self.getX(), self.getY(), self.getWidth());
        }
        if (row != null) FeaturedServerVanillaRenderer.after(graphics, row, mouseX, mouseY);
    }

    @ModifyArg(method = "extractContent", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Ljava/lang/String;III)V"), index = 1)
    private String polyplus$fitBacServerName(String name) {
        var self = (ServerSelectionList.OnlineServerEntry) (Object) this;
        return BacServerBadge.fitName(self.getServerData(), name, self.getWidth());
    }

    @ModifyVariable(method = "extractContent", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private boolean polyplus$hideVanillaControls(boolean hovered) {
        var row = FeaturedServerRowRegistry.get(this);
        return (row == null || !row.header()) && hovered;
    }

    @ModifyExpressionValue(
        method = "extractContent",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ServerList;size()I")
    )
    private int polyplus$includePromotedControls(int savedServerCount) {
        return controlServerCount(savedServerCount);
    }
    //?}

    //? if < 1.21.10 {
    /*@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void polyplus$mouseClicked(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
        var row = FeaturedServerRowRegistry.get(this);
        if (row == null) return;
        if (button != InputConstants.MOUSE_BUTTON_LEFT) {
            cir.setReturnValue(false);
            return;
        }
        if (handleSpecialClick(row, mouseX, mouseY)) {
            cir.setReturnValue(true);
            return;
        }
        row.list().setSelected((ServerSelectionList.OnlineServerEntry) (Object) this);
        if (row.registerClick(System.currentTimeMillis())) row.screen().joinSelectedServer();
        cir.setReturnValue(true);
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void polyplus$keyPressed(int keyCode, int scanCode, int modifiers, CallbackInfoReturnable<Boolean> cir) {
        var row = FeaturedServerRowRegistry.get(this);
        if (row == null) return;
        if (!row.header() && (keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER)) {
            row.screen().joinSelectedServer();
            cir.setReturnValue(true);
        } else {
            cir.setReturnValue(false);
        }
    }
    *///?} else {
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void polyplus$mouseClicked(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        var row = FeaturedServerRowRegistry.get(this);
        if (row == null) return;
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
            cir.setReturnValue(false);
            return;
        }
        if (handleSpecialClick(row, event.x(), event.y())) {
            cir.setReturnValue(true);
            return;
        }
        row.list().setSelected((ServerSelectionList.OnlineServerEntry) (Object) this);
        if (doubleClick) row.screen().join(row.data());
        cir.setReturnValue(true);
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void polyplus$keyPressed(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        var row = FeaturedServerRowRegistry.get(this);
        if (row == null) return;
        if (!row.header() && event.isSelection()) {
            row.screen().join(row.data());
            cir.setReturnValue(true);
        } else {
            cir.setReturnValue(false);
        }
    }
    //?}

    @Inject(method = "updateServerList", at = @At("HEAD"), cancellable = true)
    private void polyplus$neverPersistRemoteServer(CallbackInfo ci) {
        if (FeaturedServerRowRegistry.get(this) != null) ci.cancel();
    }

    @Inject(method = "getNarration", at = @At("HEAD"), cancellable = true)
    private void polyplus$headerNarration(CallbackInfoReturnable<Component> cir) {
        var row = FeaturedServerRowRegistry.get(this);
        if (row != null && row.header()) {
            cir.setReturnValue(Component.translatable("polyplus.featured.sponsored"));
        }
    }

    private boolean handleSpecialClick(FeaturedServerRowRegistry.Row row, double mouseX, double mouseY) {
        if (row.header()) return true;
        if (row.dismissHit(mouseX, mouseY)) {
            var campaign = row.server().getFeatured();
            if (campaign != null) {
                if (row.promoted()) FeaturedServers.dismissMultiplayer(campaign.getCampaignId());
                else FeaturedServers.restoreMultiplayer(campaign.getCampaignId());
            }
            ((FeaturedServerListAccess) row.list()).polyplus$rebuildFeaturedServers();
            return true;
        }
        int iconX = row.x();
        int iconY = row.y();
        //? if >= 1.21.10 {
        iconX += 2;
        iconY += 2;
        //?}
        int relativeX = (int) Math.floor(mouseX) - iconX;
        int relativeY = (int) Math.floor(mouseY) - iconY;
        if (relativeX < 0 || relativeX >= 32 || relativeY < 0 || relativeY >= 32) return false;

        var access = (FeaturedServerListAccess) row.list();
        if (relativeX >= 16) {
            access.polyplus$saveFeaturedServer(row, 0);
            //? if < 1.21.10 {
            /*row.screen().joinSelectedServer();
            *///?} else {
            row.screen().join(row.data());
            //?}
            return true;
        }

        int index = ((AbstractSelectionListAccessor) row.list()).polyplus$children().indexOf(row.entry());
        int savedServerCount = controlServerCount(row.screen().getServers().size());
        if (relativeY < 16 && index > 0) {
            access.polyplus$saveFeaturedServer(row, -1);
            return true;
        }
        if (relativeY >= 16 && index < savedServerCount - 1) {
            access.polyplus$saveFeaturedServer(row, 1);
            return true;
        }
        return false;
    }

    private int controlServerCount(int savedServerCount) {
        var row = FeaturedServerRowRegistry.get(this);
        return row != null && row.promoted()
            ? savedServerCount + FeaturedServerRowRegistry.promotedCount(row.list())
            : savedServerCount;
    }
}
//?} else {
/*import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.gui.widget.ServerListEntryWidget;
import net.minecraft.client.options.ServerListEntry;
import org.polyfrost.polyplus.client.featured.BacServerBadge;
import org.polyfrost.polyplus.client.featured.FeaturedServerListAccess;
import org.polyfrost.polyplus.client.featured.FeaturedServerRowRegistry;
import org.polyfrost.polyplus.client.featured.FeaturedServerVanillaRenderer;
import org.polyfrost.polyplus.client.featured.FeaturedServers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerListEntryWidget.class)
public abstract class MixinOnlineServerEntry {
    @Shadow @Final private ServerListEntry entry;

    @Inject(method = "render", at = @At("HEAD"))
    private void polyplus$beforeRender(
        int index, int x, int y, int width, int height, int mouseX, int mouseY, boolean hovered, CallbackInfo ci
    ) {
        FeaturedServerVanillaRenderer.serverCard(x, y, width, height, hovered);
        var row = FeaturedServerRowRegistry.get(this);
        if (row != null) FeaturedServerVanillaRenderer.before(row, x, y, width, height);
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void polyplus$afterRender(
        int index, int x, int y, int width, int height, int mouseX, int mouseY, boolean hovered, CallbackInfo ci
    ) {
        BacServerBadge.draw(entry, x, y, width);
        var row = FeaturedServerRowRegistry.get(this);
        if (row != null) FeaturedServerVanillaRenderer.after(row, mouseX, mouseY);
    }

    @ModifyArg(method = "render", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/render/TextRenderer;draw(Ljava/lang/String;III)I", ordinal = 0), index = 0)
    private String polyplus$fitBacServerName(String name, @Local(argsOnly = true, ordinal = 3) int width) {
        return BacServerBadge.fitName(entry, name, width);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void polyplus$mouseClicked(
        int index, int mouseX, int mouseY, int button, int entryMouseX, int entryMouseY,
        CallbackInfoReturnable<Boolean> cir
    ) {
        var row = FeaturedServerRowRegistry.get(this);
        if (row == null) return;
        var access = (FeaturedServerListAccess) row.list();
        if (row.dismissHit(mouseX, mouseY)) {
            var campaign = row.server().getFeatured();
            if (campaign != null) {
                if (row.promoted()) FeaturedServers.dismissMultiplayer(campaign.getCampaignId(), false);
                else FeaturedServers.restoreMultiplayer(campaign.getCampaignId());
            }
            access.polyplus$rebuildFeaturedServers();
            cir.setReturnValue(true);
            return;
        }
        if (entryMouseX > 16 && entryMouseX < 32) {
            access.polyplus$saveFeaturedServer(row);
            row.screen().connect();
            cir.setReturnValue(true);
        }
    }
}
*///?}
