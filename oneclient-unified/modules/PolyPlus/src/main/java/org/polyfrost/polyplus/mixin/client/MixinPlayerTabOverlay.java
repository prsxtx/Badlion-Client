package org.polyfrost.polyplus.mixin.client;

//? if > 1.8.9 {
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import org.polyfrost.polyplus.client.PolyPlusBadge;
import org.polyfrost.polyplus.client.titans.TitansRankBadges;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

//? if >= 26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?}

//? if < 26.1 {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}

@Mixin(value = PlayerTabOverlay.class, priority = 1500)
public class MixinPlayerTabOverlay {
    @WrapOperation(
        //? if >= 26.1 {
        method = "extractRenderState",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"
        )
        //?} elif >= 1.21.8 {
        /*method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"
        )
        *///?} else {
        /*method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)I"
        )
        *///?}
    )
    //? if >= 26.1 {
    private void polyplus$tabBadge(
        GuiGraphicsExtractor graphics,
        Font font,
        Component name,
        int x,
        int y,
        int color,
        Operation<Void> original,
        @Local PlayerInfo info, @Local(index = 15) int columnWidth,
        @Local(index = 14) int scoreWidth, @Local(index = 13) boolean head
    ) {
        var uuid = PolyPlusBadge.tabRankUuid(info);
        int room = Math.max(0, columnWidth - (head ? 9 : 0) - 13 - scoreWidth);
        int offset = polyplus$badgeOffset(info);
        if (offset > room - TitansRankBadges.tabAdvance(uuid)) offset = 0;
        y += TitansRankBadges.tabYOffset();
        if (offset != 0) PolyPlusBadge.blitTab(graphics, x, y);
        name = polyplus$fitName(font, name, room - offset - TitansRankBadges.tabAdvance(uuid));
        TitansRankBadges.drawTab(graphics, uuid, x + offset, y, font.width(name));
        original.call(graphics, font, name, x + offset + TitansRankBadges.tabNameOffset(uuid), y, color);
    }
    //?} elif >= 1.21.8 {
    /*private void polyplus$tabBadge(
        GuiGraphics graphics,
        Font font,
        Component name,
        int x,
        int y,
        int color,
        Operation<Void> original,
        @Local PlayerInfo info, @Local(index = 15) int columnWidth,
        @Local(index = 14) int scoreWidth, @Local(index = 13) boolean head
    ) {
        var uuid = PolyPlusBadge.tabRankUuid(info);
        int room = Math.max(0, columnWidth - (head ? 9 : 0) - 13 - scoreWidth);
        int offset = polyplus$badgeOffset(info);
        if (offset > room - TitansRankBadges.tabAdvance(uuid)) offset = 0;
        y += TitansRankBadges.tabYOffset();
        if (offset != 0) PolyPlusBadge.blitTab(graphics, x, y);
        name = polyplus$fitName(font, name, room - offset - TitansRankBadges.tabAdvance(uuid));
        TitansRankBadges.drawTab(graphics, uuid, x + offset, y, font.width(name));
        original.call(graphics, font, name, x + offset + TitansRankBadges.tabNameOffset(uuid), y, color);
    }
    *///?} else {
    /*private int polyplus$tabBadge(
        GuiGraphics graphics,
        Font font,
        Component name,
        int x,
        int y,
        int color,
        Operation<Integer> original,
        @Local PlayerInfo info, @Local(index = 15) int columnWidth,
        @Local(index = 14) int scoreWidth, @Local(index = 13) boolean head
    ) {
        var uuid = PolyPlusBadge.tabRankUuid(info);
        int room = Math.max(0, columnWidth - (head ? 9 : 0) - 13 - scoreWidth);
        int offset = polyplus$badgeOffset(info);
        if (offset > room - TitansRankBadges.tabAdvance(uuid)) offset = 0;
        y += TitansRankBadges.tabYOffset();
        if (offset != 0) PolyPlusBadge.blitTab(graphics, x, y);
        name = polyplus$fitName(font, name, room - offset - TitansRankBadges.tabAdvance(uuid));
        TitansRankBadges.drawTab(graphics, uuid, x + offset, y, font.width(name));
        return original.call(graphics, font, name, x + offset + TitansRankBadges.tabNameOffset(uuid), y, color);
    }
    *///?}

    @Unique
    private static Component polyplus$fitName(Font font, Component name, int room) {
        if (room <= 0) return Component.empty();
        if (font.width(name) <= room) return name;
        int ellipsis = font.width("…");
        var truncated = Component.empty();
        font.substrByWidth(name, Math.max(0, room - ellipsis)).visit((style, text) -> {
            truncated.append(Component.literal(text).setStyle(style));
            return Optional.empty();
        }, Style.EMPTY);
        return ellipsis <= room ? truncated.append("…") : truncated;
    }

    @WrapOperation(
        //? if >= 26.1 {
        method = "extractRenderState",
        //?} else {
        /*method = "render",
        *///?}
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Font;width(Lnet/minecraft/network/chat/FormattedText;)I",
            ordinal = 0
        )
    )
    private int polyplus$tabBadgeWidth(Font font, FormattedText text, Operation<Integer> original, @Local PlayerInfo info) {
        return original.call(font, text) + TitansRankBadges.tabAdvance(PolyPlusBadge.tabRankUuid(info)) + polyplus$badgeOffset(info);
    }

    // Keep the background, row stride and footer in agreement at every supported icon size.
    @ModifyConstant(
        //? if >= 26.1 {
        method = "extractRenderState",
        //?} else {
        /*method = "render",
        *///?}
        constant = { @Constant(intValue = 9, ordinal = 3), @Constant(intValue = 9, ordinal = 4), @Constant(intValue = 9, ordinal = 6) }
    )
    private int titans$rowHeight(int original) { return TitansRankBadges.tabRowHeight(); }

    @ModifyConstant(
        //? if >= 26.1 {
        method = "extractRenderState",
        //?} else {
        /*method = "render",
        *///?}
        constant = @Constant(intValue = 8, ordinal = 0)
    )
    private int titans$rowBackground(int original) { return TitansRankBadges.tabRowHeight() - 1; }

    @ModifyArg(
        //? if >= 26.1 {
        method = "extractRenderState",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/PlayerFaceExtractor;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/resources/Identifier;IIIZZI)V"),
        //?} elif >= 1.21.11 {
        /*method = "render",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/PlayerFaceRenderer;draw(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/resources/Identifier;IIIZZI)V"),
        *///?} elif >= 1.21.8 {
        /*method = "render",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/PlayerFaceRenderer;draw(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/resources/ResourceLocation;IIIZZI)V"),
        *///?} else {
        /*method = "render",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/PlayerFaceRenderer;draw(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/resources/ResourceLocation;IIIZZ)V"),
        *///?}
        index = 3
    )
    private int titans$centerHead(int y) { return y + TitansRankBadges.tabYOffset(); }

    @ModifyArg(
        //? if >= 26.1 {
        method = "extractRenderState",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/PlayerTabOverlay;extractPingIcon(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIILnet/minecraft/client/multiplayer/PlayerInfo;)V"),
        //?} else {
        /*method = "render",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/PlayerTabOverlay;renderPingIcon(Lnet/minecraft/client/gui/GuiGraphics;IIILnet/minecraft/client/multiplayer/PlayerInfo;)V"),
        *///?}
        index = 3
    )
    private int titans$centerPing(int y) { return y + TitansRankBadges.tabYOffset(); }

    @ModifyArg(
        //? if >= 26.1 {
        method = "extractRenderState",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/PlayerTabOverlay;extractTablistScore(Lnet/minecraft/world/scores/Objective;ILnet/minecraft/client/gui/components/PlayerTabOverlay$ScoreDisplayEntry;IILjava/util/UUID;Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"),
        //?} else {
        /*method = "render",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/PlayerTabOverlay;renderTablistScore(Lnet/minecraft/world/scores/Objective;ILnet/minecraft/client/gui/components/PlayerTabOverlay$ScoreDisplayEntry;IILjava/util/UUID;Lnet/minecraft/client/gui/GuiGraphics;)V"),
        *///?}
        index = 1
    )
    private int titans$centerScore(int y) { return y + TitansRankBadges.tabYOffset(); }

    @Unique
    private static int polyplus$badgeOffset(PlayerInfo info) {
        return info != null && PolyPlusBadge.shouldBadgeTab(info) ? PolyPlusBadge.BADGE_ADVANCE : 0;
    }
}
//?} else {
/*import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.Arrays;
import net.minecraft.client.gui.overlay.PlayerTabOverlay;
import net.minecraft.client.network.PlayerInfo;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardObjective;
import org.polyfrost.polyplus.client.PolyPlusBadge;
import org.polyfrost.polyplus.client.titans.TitansRankBadges;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = PlayerTabOverlay.class, priority = 1500)
public class MixinPlayerTabOverlay {
    @WrapOperation(
        method = "render",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/TextRenderer;getWidth(Ljava/lang/String;)I", ordinal = 0)
    )
    private int polyplus$tabBadgeWidth(TextRenderer font, String text, Operation<Integer> original, @Local PlayerInfo info) {
        return original.call(font, text) + TitansRankBadges.tabAdvance(PolyPlusBadge.tabRankUuid(info)) + polyplus$badgeOffset(info);
    }

    @WrapOperation(
        method = "render",
        at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/client/render/TextRenderer;drawWithShadow(Ljava/lang/String;FFI)I", ordinal = 1),
            @At(value = "INVOKE", target = "Lnet/minecraft/client/render/TextRenderer;drawWithShadow(Ljava/lang/String;FFI)I", ordinal = 2)
        }
    )
    private int polyplus$tabBadge(TextRenderer font, String text, float x, float y, int color, Operation<Integer> original,
        @Local PlayerInfo info, @Local(index = 13) int columnWidth,
        @Local(index = 12) int scoreWidth, @Local(index = 11) boolean head) {
        var uuid = PolyPlusBadge.tabRankUuid(info);
        int room = Math.max(0, columnWidth - (head ? 9 : 0) - 13 - scoreWidth);
        int offset = polyplus$badgeOffset(info);
        int rankWidth = TitansRankBadges.tabAdvance(uuid);
        if (offset > room - rankWidth) offset = 0;
        int textRoom = Math.max(0, room - offset - rankWidth);
        if (font.getWidth(text) > textRoom) {
            int ellipsis = font.getWidth("...");
            text = textRoom < ellipsis ? "" : font.trim(text, textRoom - ellipsis) + "§r...";
        }
        y += TitansRankBadges.tabYOffset();
        if (offset != 0) polyplus$queueBadge((int) x, (int) y);
        TitansRankBadges.drawTab(uuid, (int) x + offset, (int) y, font.getWidth(text));
        return original.call(font, text, x + offset + TitansRankBadges.tabNameOffset(uuid), y, color);
    }

    // argentum batches the backgrounds until render returns, so draw badges after its wrapper
    @WrapMethod(method = "render", order = 2000)
    private void polyplus$drawBadges(int width, Scoreboard scoreboard, ScoreboardObjective objective, Operation<Void> original) {
        polyplus$badgeCount = 0;
        TitansRankBadges.beginTab();
        try {
            original.call(width, scoreboard, objective);
        } finally {
            for (int i = 0; i < polyplus$badgeCount; i++) {
                PolyPlusBadge.blitTab(polyplus$badges[i * 2], polyplus$badges[i * 2 + 1]);
            }
            polyplus$badgeCount = 0;
            TitansRankBadges.flushTab();
        }
    }

    @Unique
    private int[] polyplus$badges = new int[32];

    @Unique
    private int polyplus$badgeCount;

    @Unique
    private void polyplus$queueBadge(int x, int y) {
        int index = polyplus$badgeCount++ * 2;
        if (index + 1 >= polyplus$badges.length) polyplus$badges = Arrays.copyOf(polyplus$badges, polyplus$badges.length * 2);
        polyplus$badges[index] = x;
        polyplus$badges[index + 1] = y;
    }

    @ModifyConstant(method = "render", constant = { @Constant(intValue = 9, ordinal = 1), @Constant(intValue = 9, ordinal = 2), @Constant(intValue = 9, ordinal = 4) })
    private int titans$rowHeight(int original) { return TitansRankBadges.tabRowHeight(); }

    @ModifyConstant(method = "render", constant = @Constant(intValue = 8, ordinal = 0))
    private int titans$rowBackground(int original) { return TitansRankBadges.tabRowHeight() - 1; }

    @ModifyArg(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiElement;drawTexture(IIFFIIIIFF)V"), index = 1)
    private int titans$centerHead(int y) { return y + TitansRankBadges.tabYOffset(); }

    @ModifyArg(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/overlay/PlayerTabOverlay;renderPing(IIILnet/minecraft/client/network/PlayerInfo;)V"), index = 2)
    private int titans$centerPing(int y) { return y + TitansRankBadges.tabYOffset(); }

    @ModifyArg(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/overlay/PlayerTabOverlay;renderDisplayScore(Lnet/minecraft/scoreboard/ScoreboardObjective;ILjava/lang/String;IILnet/minecraft/client/network/PlayerInfo;)V"), index = 1)
    private int titans$centerScore(int y) { return y + TitansRankBadges.tabYOffset(); }


    @Unique
    private static int polyplus$badgeOffset(PlayerInfo info) {
        return info != null && PolyPlusBadge.shouldBadgeTab(info) ? PolyPlusBadge.BADGE_ADVANCE : 0;
    }
}
*///?}