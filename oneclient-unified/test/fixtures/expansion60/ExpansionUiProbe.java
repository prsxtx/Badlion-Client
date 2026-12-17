package badlion.test;

/** Real Compose pages, native pointer clicks, and benchmark lifecycle in an offline test world. */
public final class ExpansionUiProbe extends ScrollbarProbe {
    private int tick;
    private boolean done;
    private void open(String route) throws Exception { call(Class.forName("org.polyfrost.oneconfig.api.ui.v1.OneConfigUI"), "open", route); }
    @Override public void onInitializeClient() {
        try {
            mc = net.fabricmc.loader.api.FabricLoader.getInstance().getGameInstance();
            Class.forName("org.polyfrost.oneconfig.api.event.v1.EventManager").getMethod("register", Class.class, Runnable.class)
                .invoke(null, Class.forName("org.polyfrost.oneconfig.api.event.v1.events.TickEvent$End"), (Runnable)this::step);
        } catch (Exception failure) { throw new IllegalStateException(failure); }
    }
    private void step() {
        if (done) return;
        try {
            if (!worldReady()) return;
            tick++;
            if (tick == 20) {
                call(platform(), "setScreen", (Object)null);
                Class<?> options = Class.forName("org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig");
                Object manager = singleton("org.polyfrost.oneconfig.api.notifications.v1.NotificationsManager");
                Class<?> notification = Class.forName("org.polyfrost.oneconfig.api.notifications.v1.Notification");
                Class<?> type = Class.forName("org.polyfrost.oneconfig.api.notifications.v1.NotificationType");
                // Resolve only the overload under test. Class.getConstructor enumerates obsolete
                // binary-compatibility overloads whose optional Skia type is absent at runtime.
                Object info = java.lang.invoke.MethodHandles.publicLookup().findConstructor(notification,
                    java.lang.invoke.MethodType.methodType(void.class, String.class, String.class)).invoke("Focus fixture", "Information");
                Object error = java.lang.invoke.MethodHandles.publicLookup().findConstructor(notification,
                    java.lang.invoke.MethodType.methodType(void.class, String.class, String.class, type)).invoke("Focus fixture", "Error", type.getField("ERROR").get(null));
                call(manager, "push", info); call(manager, "push", error);
                call(options, "setFocusWhilePlaying", true);
                call(singleton("org.polyfrost.polyplus.client.features.ClientFocus"), "tick");
                java.util.List<?> active = (java.util.List<?>)call(manager, "getActive");
                check(!active.contains(info) && active.contains(error), "Focus mode failed to distinguish information from errors");
                check(((java.util.List<?>)call(manager, "getHistory")).contains(info), "Focus mode discarded notification history");
                call(options, "setFocusWhilePlaying", false); call(singleton("org.polyfrost.polyplus.client.features.ClientFocus"), "tick"); call(manager, "clearAll");
            }
            if (tick == 40) open("polyplus:performance");
            if (tick == 85) { check(find("Performance overlay") != null, "Performance page did not compose"); shot(); click("Performance overlay"); }
            if (tick == 87) button(false);
            if (tick == 100) {
                check((Boolean)call(Class.forName("org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig"), "getPerformanceHud"), "Native click did not enable the overlay");
                click("Fixed preview benchmark");
            }
            if (tick == 102) button(false);
            if (tick == 130) { check(find("Cosmetic preview benchmark · orbit v1") != null, "Benchmark scene did not open"); click("Warm up & record"); }
            if (tick == 132) button(false);
            if (tick == 260) {
                Object performance = singleton("org.polyfrost.polyplus.client.features.ClientPerformance");
                check((Boolean)call(performance, "getSceneBenchmark"), "Fixed benchmark did not start after warmup");
                check((Boolean)call(performance, "benchmarking"), "Benchmark has no active recording");
                check("cosmetic-studio-orbit-v1".equals(call(performance, "getBenchmarkScenario")), "Incorrect scenario metadata");
                shot(); click("Back to measurements");
            }
            if (tick == 262) button(false);
            if (tick == 290) {
                check(!(Boolean)call(singleton("org.polyfrost.polyplus.client.features.ClientPerformance"), "getSceneBenchmark"), "Closing the scene leaked its recording state");
                open("polyplus:rank-preview");
            }
            if (tick == 330) { check(find("Rank preview") != null, "Rank preview failed to compose"); shot(); open("polyplus:journal"); }
            if (tick == 370) { check(find("Save note") != null, "Session and notes page failed to compose"); shot(); open("polyplus:keyboard-map"); }
            if (tick == 410) { check(find("Keyboard map") != null, "Keyboard map failed to compose"); shot(); open("polyplus:support"); }
            if (tick == 450) { check(find("Send report") != null, "Support form failed to compose"); check(find("Replay-System: Momentan noch in Arbeit.")!=null,"Replay work-in-progress status is missing"); shot(); call(singleton("org.polyfrost.polyplus.client.gui.PolyPlusOneConfigIntegration"), "openCosmetics"); }
            if (tick == 490) { check(find("Sort: Catalog") != null, "Cosmetics sorting is missing"); click("Pin comparison A"); }
            if (tick == 492) button(false);
            if (tick == 510) click("Compare A / B");
            if (tick == 512) button(false);
            if (tick == 545) { check(find("A · pinned look") != null && find("B · current preview") != null, "A/B comparison failed to compose"); shot(); click("Back to wardrobe"); }
            if (tick == 547) button(false);
            if (tick == 580) {
                check(find("Sort: Catalog") != null, "Comparison did not return to wardrobe");
                click("Capes");
            }
            if (tick == 582) button(false);
            if (tick == 600) setText("Search cosmetics","golden");
            if (tick == 625) {
                Class<?> options=Class.forName("org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig");
                check("golden".equals(call(options,"getWardrobeQuery")),"Search filter was not saved");
                check("cape".equals(call(options,"getWardrobeCategory")),"Category was not saved");
                click("Golden Alpha");
            }
            if (tick == 627) button(false);
            if (tick == 630) click("Equip");
            if (tick == 632) button(false);
            if (tick == 637) {
                String expected=null;
                for(Object entry:(java.util.List<?>)call(Class.forName("org.badlion.titans.cosmetics.CosmeticCatalog"),"entries","cape"))
                    if("Golden Alpha".equals(call(entry,"label")))expected=(String)call(entry,"id");
                Object service=singleton("org.polyfrost.polyplus.client.titans.TitansService");
                check(expected!=null&&expected.equals(call(call(service,"selection"),"id","cape")),"Native Equip click did not apply Golden Alpha");
                check(((String)call(service,"getEquipStatus")).startsWith("Equipped locally"),"Equip feedback misrepresented the offline state");
            }
            if (tick == 640) call(platform(),"setScreen",(Object)null);
            if (tick == 645) call(singleton("org.polyfrost.polyplus.client.gui.PolyPlusOneConfigIntegration"),"openCosmetics");
            if (tick == 675) {
                check(find("golden")!=null,"Saved filter was not restored after reopening");
                setText("golden","");
                call(call(mc,"getWindow"),"setWindowed",Integer.valueOf(960),Integer.valueOf(540));
            }
            if (tick == 710) {
                Object window=call(mc,"getWindow");System.out.println("BADLION_PROBE_COMPACT_WINDOW "+call(window,"getWidth")+"x"+call(window,"getHeight"));
                shot();check(((Number)call(window,"getWidth")).intValue()<=1000,"Native window resize did not apply");
                check(find("Show preview & equip")!=null,"Compact selection layout did not activate");click("Show preview & equip");
            }
            if (tick == 712) button(false);
            if (tick == 740) {check(find("Back to selection")!=null,"Compact preview navigation is missing");shot();click("Back to selection");}
            if (tick == 742) button(false);
            if (tick == 770) {
                check(find("Show preview & equip")!=null,"Compact preview did not return to selection");
                System.out.println("BADLION_EXPANSION_UI_PASS {\"performance\":true,\"benchmarkLifecycle\":true,\"rankPreview\":true,\"sessionNotes\":true,\"keyboardMap\":true,\"supportForm\":true,\"comparison\":true,\"filterPersistence\":true,\"compactNavigation\":true,\"equip\":true}");
                done = true; System.exit(0);
            }
        } catch (Throwable failure) { failure.printStackTrace(); System.out.println("BADLION_EXPANSION_UI_FAIL " + failure); done = true; System.exit(1); }
    }
}
