package badlion.test;

import java.lang.reflect.Method;
import java.lang.reflect.InvocationTargetException;
import net.fabricmc.loader.api.FabricLoader;

/** Reproduce the menu interaction with the external FWM JAR in a disposable world. */
public final class FwmMenuProbe extends ScrollbarProbe {
    private int ticks, openedAt, frames, titleTicks;
    private Object modsScreen, fabricMenu, fwmScreen;
    private Object overlay;
    private int stage;
    private boolean done;

    @Override public void onInitializeClient() {
        try {
            mc = FabricLoader.getInstance().getGameInstance();
            Method register = Class.forName("org.polyfrost.oneconfig.api.event.v1.EventManager")
                .getMethod("register", Class.class, Runnable.class);
            String events = "org.polyfrost.oneconfig.api.event.v1.events.";
            register.invoke(null, Class.forName(events + "TickEvent$End"), (Runnable)this::step);
            register.invoke(null, Class.forName(events + "FramebufferRenderEvent$End"), (Runnable)() -> frames++);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private void step() {
        if (done) return;
        try {
            if (!worldReady()) {
                Object menu = call(platform(), "currentScreen");
                if (menu != null && menu.getClass().getName().equals("net.minecraft.client.gui.screens.TitleScreen")
                    && ++titleTicks == 20) {
                    System.out.println("BADLION_FWM_LOAD_TEST_WORLD");
                    call(call(mc, "createWorldOpenFlows"), "openWorld", "Cosmetics Test", (Runnable) () -> {});
                }
                return;
            }
            if (++ticks < 60) return;
            if (openedAt == 0) {
                check(FabricLoader.getInstance().isModLoaded("fwm"), "FWM was not loaded");
                System.out.println("BADLION_FWM_OPEN_MODS");
                call(singleton("org.polyfrost.polyplus.client.gui.PolyPlusOneConfigIntegration"), "openMods");
                openedAt = frames;
                return;
            }
            if (frames - openedAt < 30) return;
            Object current = call(platform(), "currentScreen");
            if (stage == 0) {
                check(current != null && current.getClass().getName().contains("OneConfigUIScreen"), "Badlion Mods screen did not open: " + current);
                modsScreen = current;
                openedAt = frames;
                stage = 1;
                return;
            }
            if (stage == 1) {
                check(modsScreen == current, "Mods screen closed unexpectedly");
                check(!nodes().isEmpty(), "Mod menu has no UI content");
                System.out.println("BADLION_FWM_MODS_RENDERED");
                if (FabricLoader.getInstance().isModLoaded("modmenu")) {
                    Class<?> type = Class.forName("com.terraformersmc.modmenu.gui.ModsScreen");
                    fabricMenu = type.getConstructors()[0].newInstance(modsScreen);
                    call(platform(), "setScreen", fabricMenu);
                } else {
                    Object card = find("FWM Mod");
                    check(card != null, "FWM has no entry in the Badlion settings menu");
                    Object onClick = call(singleton("androidx.compose.ui.semantics.SemanticsActions"), "getOnClick");
                    Object action = null;
                    while (card != null && action == null) {
                        try {
                            Object semantics = call(call(card, "getConfig"), "get", onClick);
                            action = call(semantics, "getAction");
                        } catch (InvocationTargetException missing) {
                            if (!(missing.getCause() instanceof IllegalStateException)) throw missing;
                        }
                        card = call(card, "getParent");
                    }
                    check(action != null && Boolean.TRUE.equals(call(action, "invoke")), "FWM card did not accept a click");
                }
                openedAt = frames;
                stage = 2;
                return;
            }
            if (stage == 2 && fabricMenu != null) {
                check(current == fabricMenu, "Fabric Mod Menu did not open");
                call(fabricMenu, "safelyOpenConfigScreen", "fwm");
                openedAt = frames;
                stage = 3;
                return;
            }
            if (stage <= 3 && fwmScreen == null) {
                check(current != null && current.getClass().getName().equals("net.friendswithmoney.fwm.ui.LauncherScreen"),
                    "FWM settings did not open: " + current);
                fwmScreen = current;
                openedAt = frames;
                return;
            }
            if (stage <= 3) {
                check(current == fwmScreen, "FWM settings closed unexpectedly");
                System.out.println("BADLION_FWM_SETTINGS_RENDERED");
                call(fwmScreen, "onClose");
                openedAt = frames;
                stage = 4;
                return;
            }
            if (stage == 4) {
                check(current == (fabricMenu == null ? modsScreen : fabricMenu), "FWM did not return to the parent menu");
                Class<?> type = Class.forName("org.polyfrost.polyplus.client.gui.SocialOverlayScreen");
                overlay = type.getConstructors()[0].newInstance(current);
                System.out.println("BADLION_FWM_OPEN_SOCIAL");
                call(platform(), "setScreen", overlay);
                openedAt = frames;
                stage = 5;
                return;
            }
            check(current == overlay, "Badlion overlay closed unexpectedly");
            var blur = Class.forName("org.polyfrost.oneconfig.internal.ThemeConfig").getField("enableBackgroundBlur");
            boolean previousBlur = blur.getBoolean(null);
            try {
                blur.setBoolean(null, false);
                check(((Float)call(overlay, "blurAlpha")) == 0f, "Blur did not respect the off setting");
                blur.setBoolean(null, true);
                check(((Float)call(overlay, "blurAlpha")) > 0f, "Blur did not respect the on setting");
            } finally {
                blur.setBoolean(null, previousBlur);
            }
            if (stage == 5) {
                Class<?> type = Class.forName("org.polyfrost.polyplus.client.gui.AccountSwitcherScreen");
                overlay = type.getConstructors()[0].newInstance(fabricMenu == null ? modsScreen : fabricMenu);
                System.out.println("BADLION_FWM_OPEN_ACCOUNT");
                call(platform(), "setScreen", overlay);
                openedAt = frames;
                stage = 6;
                return;
            }
            done = true;
            System.out.println("BADLION_FWM_PASS");
        } catch (Throwable t) {
            done = true;
            t.printStackTrace();
            System.out.println("BADLION_FWM_FAIL");
        }
    }
}
