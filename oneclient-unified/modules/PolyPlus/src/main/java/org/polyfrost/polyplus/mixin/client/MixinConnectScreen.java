package org.polyfrost.polyplus.mixin.client;

//? if > 1.8.9 {
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.TransferState;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import org.polyfrost.polyplus.client.PolyPlusRecentServers;
import org.polyfrost.polyplus.client.gui.MenuPanorama;
import org.polyfrost.polyplus.client.launcher.SessionRefresh;
import org.polyfrost.polyplus.client.network.p2p.P2PConnectionContext;
import org.polyfrost.polyplus.client.network.p2p.P2PSessionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(ConnectScreen.class)
public class MixinConnectScreen {
    @ModifyArg(
        //? if >= 26.1 {
        method = "extractRenderState",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;centeredText(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"),
        //?} else {
        /*method = "render",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;drawCenteredString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"),
        *///?}
        index = 3
    )
    private int polyplus$placeStatus(int original) {
        Screen self = (Screen) (Object) this;
        return MenuPanorama.connectionLayoutEnabled(self) ? MenuPanorama.connectionStatusY(self.height) : original;
    }

    @ModifyArgs(method = "init", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/Button$Builder;bounds(IIII)Lnet/minecraft/client/gui/components/Button$Builder;"))
    private void polyplus$placeCancelButton(Args bounds) {
        Screen self = (Screen) (Object) this;
        if (!MenuPanorama.connectionLayoutEnabled(self)) return;
        int width = MenuPanorama.connectionButtonWidth(self.width);
        bounds.set(0, (self.width - width) / 2);
        bounds.set(1, MenuPanorama.connectionButtonY(self.height));
        bounds.set(2, width);
    }

    @Inject(method = "startConnecting", at = @At("HEAD"))
    private static void polyplus$trackConnectAttempt(
        Screen screen,
        Minecraft minecraft,
        ServerAddress address,
        ServerData serverData,
        boolean quickPlay,
        TransferState transferState,
        CallbackInfo ci
    ) {
        SessionRefresh.onConnectStarted(screen, address, serverData, quickPlay, transferState);
        if (serverData == null || !P2PSessionManager.P2P_PLACEHOLDER_IP.equals(serverData.ip)) {
            P2PConnectionContext.clearPendingJoin();
            if (serverData != null) {
                PolyPlusRecentServers.record(serverData.name, serverData.ip);
            }
        }
    }
}
//?} else {
/*import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.options.ServerListEntry;
import org.polyfrost.polyplus.client.PolyPlusRecentServers;
import org.polyfrost.polyplus.client.gui.MenuPanorama;
import org.polyfrost.polyplus.client.launcher.SessionRefresh;
import org.polyfrost.polyplus.client.network.p2p.P2PConnectionContext;
import org.polyfrost.polyplus.client.network.p2p.P2PSessionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ConnectScreen.class)
public class MixinConnectScreen extends Screen {
    @ModifyArg(
        method = "render",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screen/menu/multiplayer/ConnectScreen;drawCenteredString(Lnet/minecraft/client/render/TextRenderer;Ljava/lang/String;III)V"),
        index = 3
    )
    private int polyplus$placeStatus(int original) {
        return MenuPanorama.connectionLayoutEnabled(this) ? MenuPanorama.connectionStatusY(height) : original;
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void polyplus$placeCancelButton(CallbackInfo ci) {
        if (!MenuPanorama.connectionLayoutEnabled(this) || buttons.isEmpty()) return;
        ButtonWidget cancel = buttons.get(0);
        int buttonWidth = MenuPanorama.connectionButtonWidth(width);
        cancel.setWidth(buttonWidth);
        cancel.x = (width - buttonWidth) / 2;
        cancel.y = MenuPanorama.connectionButtonY(height);
    }

    @Inject(
        method = "<init>(Lnet/minecraft/client/gui/screen/Screen;Lnet/minecraft/client/Minecraft;Lnet/minecraft/client/options/ServerListEntry;)V",
        at = @At("RETURN")
    )
    private void polyplus$trackConnectAttempt(Screen parent, Minecraft minecraft, ServerListEntry server, CallbackInfo ci) {
        SessionRefresh.onConnectStarted(parent, server);
        if (server != null && !P2PSessionManager.P2P_PLACEHOLDER_IP.equals(server.ip)) {
            PolyPlusRecentServers.record(server.name, server.ip);
        }
    }

    @Inject(method = "connect", at = @At("HEAD"))
    private void polyplus$clearStaleP2PJoin(String address, int port, CallbackInfo ci) {
        if (!P2PSessionManager.P2P_PLACEHOLDER_IP.equals(address)) {
            P2PConnectionContext.clearPendingJoin();
        }
    }
}
*///?}
