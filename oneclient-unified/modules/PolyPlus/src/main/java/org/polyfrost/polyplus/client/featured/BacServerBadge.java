package org.polyfrost.polyplus.client.featured;

import net.minecraft.client.Minecraft;
import org.polyfrost.polyplus.client.serverapi.BacServerStatusAccess;

//? if > 1.8.9 {
import net.minecraft.client.multiplayer.ServerData;
//? if >= 26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}
//? if >= 1.21.11 {
import net.minecraft.resources.Identifier;
//?} else {
/*
import net.minecraft.resources.ResourceLocation;
*///?}
//? if >= 1.21.10 {
import net.minecraft.client.renderer.RenderPipelines;
//?}
//?} else {
/*import net.minecraft.client.gui.GuiElement;
import net.minecraft.client.options.ServerListEntry;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.resource.Identifier;
*///?}

public final class BacServerBadge {
    private static final int WIDTH = 31;
    private static final int HEIGHT = 10;
    private static final int GAP = 4;
    private static final int NAME_OFFSET = 35;
    private static final int TEXTURE_WIDTH = 425;
    private static final int TEXTURE_HEIGHT = 138;
    private static final String PATH = "textures/gui/bac-server.png";

    private BacServerBadge() {}

    //? if > 1.8.9 {
    //? if >= 1.21.11 {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("polyplus", PATH);
    //?} else {
    /*private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("polyplus", PATH);
    *///?}
    //? if >= 1.21.10 {
    private static final int STATUS_RIGHT_GAP = 22;
    private static final int TOP_INSET = 2;
    //?} else {
    /*private static final int STATUS_RIGHT_GAP = 20;
    private static final int TOP_INSET = 0;
    *///?}

    public static int reservedWidth(ServerData server, int rowWidth) {
        return hasBadge(server) && badgeOffset(server, rowWidth) >= NAME_OFFSET + TOP_INSET ? WIDTH + GAP : 0;
    }

    public static String fitName(ServerData server, String name, int rowWidth) {
        if (reservedWidth(server, rowWidth) == 0) return name;
        var font = Minecraft.getInstance().font;
        int available = badgeOffset(server, rowWidth) - NAME_OFFSET - TOP_INSET - GAP;
        if (font.width(name) <= available) return name;
        int ellipsis = font.width("…");
        return available >= ellipsis ? font.plainSubstrByWidth(name, available - ellipsis) + "…" : "";
    }

    public static void draw(
        //? if >= 26.1 {
        GuiGraphicsExtractor graphics,
        //?} else {
        /*GuiGraphics graphics,
        *///?}
        ServerData server, int left, int top, int rowWidth
    ) {
        if (reservedWidth(server, rowWidth) == 0) return;
        int x = left + badgeOffset(server, rowWidth);
        int y = top + TOP_INSET;
        //? if >= 1.21.10 {
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, x, y, 0f, 0f,
            WIDTH, HEIGHT, TEXTURE_WIDTH, TEXTURE_HEIGHT, TEXTURE_WIDTH, TEXTURE_HEIGHT);
        //?} else {
        /*graphics.blit(TEXTURE, x, y, WIDTH, HEIGHT, 0f, 0f,
            TEXTURE_WIDTH, TEXTURE_HEIGHT, TEXTURE_WIDTH, TEXTURE_HEIGHT);
        *///?}
    }

    private static boolean hasBadge(ServerData server) {
        return server.state() == ServerData.State.SUCCESSFUL && server.players != null && server.motd != null
            && server.motd == ((BacServerStatusAccess) server).polyplus$bacMotd();
    }

    private static int badgeOffset(ServerData server, int rowWidth) {
        return rowWidth - STATUS_RIGHT_GAP - Minecraft.getInstance().font.width(server.status) - WIDTH - GAP;
    }
    //?} else {
    /*private static final Identifier TEXTURE = new Identifier("polyplus", PATH);
    private static final int STATUS_RIGHT_GAP = 17;

    public static int reservedWidth(ServerListEntry server, int rowWidth) {
        return hasBadge(server) && badgeOffset(server, rowWidth) >= NAME_OFFSET ? WIDTH + GAP : 0;
    }

    public static String fitName(ServerListEntry server, String name, int rowWidth) {
        if (reservedWidth(server, rowWidth) == 0) return name;
        var font = Minecraft.getInstance().textRenderer;
        int available = badgeOffset(server, rowWidth) - NAME_OFFSET - GAP;
        if (font.getWidth(name) <= available) return name;
        int ellipsis = font.getWidth("...");
        return available >= ellipsis ? font.trim(name, available - ellipsis) + "..." : "";
    }

    public static void draw(ServerListEntry server, int left, int top, int rowWidth) {
        if (reservedWidth(server, rowWidth) == 0) return;
        Minecraft.getInstance().getTextureManager().bind(TEXTURE);
        GlStateManager.enableBlend();
        GlStateManager.blendFuncSeparate(770, 771, 1, 0);
        GlStateManager.color4f(1f, 1f, 1f, 1f);
        GuiElement.drawTexture(left + badgeOffset(server, rowWidth), top, 0f, 0f,
            TEXTURE_WIDTH, TEXTURE_HEIGHT, WIDTH, HEIGHT, TEXTURE_WIDTH, TEXTURE_HEIGHT);
        GlStateManager.disableBlend();
    }

    private static boolean hasBadge(ServerListEntry server) {
        return server.ping >= 0 && server.protocol == 47 && server.status != null && !server.status.isEmpty()
            && server.motd != null && server.motd == ((BacServerStatusAccess) server).polyplus$bacMotd();
    }

    private static int badgeOffset(ServerListEntry server, int rowWidth) {
        return rowWidth - STATUS_RIGHT_GAP - Minecraft.getInstance().textRenderer.getWidth(server.status) - WIDTH - GAP;
    }
    *///?}
}
