package badlion.test;

import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.server.DownloadedPackSource;
import net.minecraft.resources.Identifier;

public final class ServerPackSwitchProbe implements ClientModInitializer {
    private static final UUID FIRST = UUID.fromString("8d22ea63-51b0-3884-9b28-7f4f772e9174");
    private static final UUID SECOND = UUID.fromString("06aec881-68bf-3d00-890c-7428cfe48b8c");
    private CompletableFuture<Void> feedback;
    private int stage;

    @Override public void onInitializeClient() {
        try {
            Class<?> events = Class.forName("org.polyfrost.oneconfig.api.event.v1.EventManager");
            events.getMethod("register", Class.class, Runnable.class).invoke(null,
                Class.forName("org.polyfrost.oneconfig.api.event.v1.events.TickEvent$End"), (Runnable)this::step);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private void step() {
        if (stage == 3) return;
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc.gui.overlay() != null || !(mc.gui.screen() instanceof TitleScreen)) return;
            DownloadedPackSource packs = mc.getDownloadedPackSource();
            if (stage == 0) {
                packs.configureForLocalWorld();
                feedback = packs.waitForPackFeedback(FIRST);
                packs.pushLocalPack(FIRST, Path.of(System.getProperty("badlion.test.pack.first")));
                stage = 1;
            } else if (feedback.isDone()) {
                feedback.join();
                if (stage == 1) {
                    if (!visible(mc, FIRST)) throw new AssertionError("Initial pack is missing");
                    System.out.println("BADLION_SERVER_PACK_FIRST_APPLIED");
                    packs.popPack(FIRST);
                    feedback = packs.waitForPackFeedback(SECOND);
                    packs.pushLocalPack(SECOND, Path.of(System.getProperty("badlion.test.pack.second")));
                    stage = 2;
                } else {
                    if (visible(mc, FIRST) || !visible(mc, SECOND)) throw new AssertionError("Pack switch did not settle");
                    var marker = Identifier.fromNamespaceAndPath("community", "font/arcade_dialog.json");
                    if (mc.getResourceManager().getResource(marker).isEmpty()) throw new AssertionError("New pack resources are missing");
                    if (mc.font.width("Resource pack accepted") <= 0) throw new AssertionError("Default text did not render");
                    checkRecoveredSprites(mc);
                    stage = 3;
                    System.out.println("BADLION_SERVER_PACK_PASS");
                }
            }
        } catch (Throwable error) {
            stage = 3;
            error.printStackTrace();
            System.out.println("BADLION_SERVER_PACK_FAIL");
        }
    }

    private boolean visible(Minecraft mc, UUID id) {
        try (var active = mc.getResourceManager().listPacks()) {
            return active.anyMatch(pack -> pack.packId().endsWith("/" + id));
        }
    }

    private void checkRecoveredSprites(Minecraft mc) {
        String recovery = System.getProperty("badlion.test.textureRecovery");
        if (recovery == null) return;
        boolean expected = Boolean.parseBoolean(recovery);
        String dir = "a04fc3f9ed53/e83a1a65d4e7/b134e0473ae3/d7b0ed0d04c1/texture/";
        var atlas = (TextureAtlas)mc.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS);
        for (String sprite : new String[]{"0b/7c/1f738cb7d645f159", "cf/fb/cd7520532033295e",
                "67/78/4195873fd1888c3b", "cc/b4/86b5fe301fea8bb9"}) {
            var id = Identifier.fromNamespaceAndPath("hugosmp", dir + sprite);
            if (atlas.getSprite(id).contents().name().equals(id) != expected) {
                throw new AssertionError("Unexpected texture atlas state for " + id);
            }
        }
        var glyph = Identifier.fromNamespaceAndPath("hugosmp", "textures/" + dir + "01/a8/13a97e1777b77fe9.png");
        if (mc.getResourceManager().getResource(glyph).isPresent() != expected) {
            throw new AssertionError("Unexpected state for missing font texture " + glyph);
        }
    }
}
