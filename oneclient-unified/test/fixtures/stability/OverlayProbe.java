package badlion.test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.fabricmc.loader.api.FabricLoader;

/** Exercise both real overlay renderers after entering an offline disposable world. */
public final class OverlayProbe extends ScrollbarProbe {
    private static final String[] MENUS = {"SocialOverlayScreen", "AccountSwitcherScreen"};
    private int ticks, loaded, stage, menu, opened;
    private volatile int frames;
    private boolean done, started;
    private Field blur;
    private boolean original;
    private final String version = System.getProperty("badlion.test.mc");

    @Override public void onInitializeClient() {
        try {
            mc = FabricLoader.getInstance().getGameInstance();
            Method register = Class.forName("org.polyfrost.oneconfig.api.event.v1.EventManager")
                .getMethod("register", Class.class, Runnable.class);
            String events = "org.polyfrost.oneconfig.api.event.v1.events.";
            register.invoke(null, Class.forName(events + "TickEvent$End"), (Runnable)this::step);
            register.invoke(null, Class.forName(events + "FramebufferRenderEvent$End"), (Runnable)() -> frames++);
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    private boolean ready() throws Exception {
        if (version.startsWith("26.")) return worldReady();
        boolean legacy = version.equals("1.8.9");
        if (field(mc, legacy ? "f_28396371" : "field_1724") != null) return true;
        if (!started && ticks > 160) {
            if (legacy) {
                started = true;
                call(mc, "m_16362034", "Cosmetics Test", "Cosmetics Test", null);
            } else if (version.equals("1.21.1") && field(mc, "field_18175") == null) {
                started = true;
                call(call(mc, "method_41735"), "method_57784", "Cosmetics Test", (Runnable)() -> {});
            }
        }
        return false;
    }

    private void offlineChecks() throws Exception {
        Object service = singleton("org.polyfrost.polyplus.client.titans.TitansService");
        Object account = call(platform(), "localPlayerUuid");
        Object saved = call(service, "selection");
        try {
            call(service, "select", "shield", "iron_revenant");
            call(service, "select", "cape", "adin");
            check("adin".equals(call(call(service, "selection"), "id", "cape")), "local cape missing");
            String status = (String)call(service, "getEquipStatus");
            check(status.startsWith("Equipped locally") && !status.contains("waiting"), "misleading status " + status);
            check(Boolean.FALSE.equals(call(service, "unequip", account, "cape", "wrong")), "stale item removed");
            check(Boolean.TRUE.equals(call(service, "unequip", account, "cape", "adin")), "could not remove cape");
            Object result = call(service, "selection");
            check(call(result, "id", "cape") == null, "cape still selected");
            check("iron_revenant".equals(call(result, "id", "shield")), "other slot was lost");
        } finally {
            call(service, "equip", saved);
        }
        Object chat = singleton("org.polyfrost.polyplus.client.social.ChatIdentity");
        call(chat, "switchTo", "offline-test-owner");
        check(call(chat, "localId").equals(call(chat, "selfId")), "offline chat identity changed");
        check(call(call(chat, "getActAs"), "getValue") == null, "offline chat still has a delegation");
        System.out.println("BADLION_OFFLINE_CHECKS_PASS");
    }

    private void step() {
        if (done) return;
        try {
            ticks++;
            if (!ready() || ++loaded < 40) return;
            if (blur == null) {
                blur = Class.forName("org.polyfrost.oneconfig.internal.ThemeConfig").getField("enableBackgroundBlur");
                original = blur.getBoolean(null);
                System.out.println("BADLION_OVERLAY_WORLD_READY");
                if (!Boolean.getBoolean("badlion.test.baseline")) offlineChecks();
            }
            if (stage == 0) {
                blur.setBoolean(null, false);
                screen = Class.forName("org.polyfrost.polyplus.client.gui." + MENUS[menu])
                    .getConstructors()[0].newInstance((Object)null);
                check(Boolean.TRUE.equals(call(screen, "inGame")), "no active world");
                call(platform(), "setScreen", screen);
                opened = frames;
                stage = 1;
            } else if (frames - opened >= 6) {
                check(call(platform(), "currentScreen") == screen, "unexpected menu change");
                float alpha = (Float)call(screen, "blurAlpha");
                if (stage == 1) {
                    check(alpha == 0f, "blur remains visible while disabled");
                    blur.setBoolean(null, true);
                    stage = 2;
                    opened = frames;
                } else if (stage == 2) {
                    if (alpha < 1f) return;
                    check(alpha == 1f, "invalid blur transition");
                    blur.setBoolean(null, false);
                    stage = 3;
                    opened = frames;
                } else {
                    check(alpha == 0f, "stale blur after changing settings");
                    call(platform(), "setScreen", (Object)null);
                    System.out.println("BADLION_OVERLAY_OK " + MENUS[menu]);
                    stage = 0;
                    loaded = 24;
                    if (++menu == MENUS.length) {
                        blur.setBoolean(null, original);
                        done = true;
                        System.out.println("BADLION_OVERLAY_PASS");
                    }
                }
            }
        } catch (Throwable t) {
            done = true;
            t.printStackTrace();
            System.out.println("BADLION_OVERLAY_FAIL " + t.getClass().getName());
        }
    }
}
