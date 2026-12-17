package org.badlion.client.fonts;

import java.util.List;

/** One persisted choice is shared by the native game renderer and the client interface. */
public final class ClientFonts {
    public record Family(String id, String name, String regular, String bold, String italic) {}
    private static final String ROOT = "assets/badlion_client/font/";
    public static final List<Family> FAMILIES = List.of(
        new Family("badlion", "Badlion", null, null, null),
        new Family("vanilla", "Minecraft", null, null, null),
        family("rubik", "Rubik", "ttf/rubik-medium.ttf", "ttf/bold/rubik-bold.ttf", "ttf/italic/rubik-mediumitalic.ttf"),
        family("open_sans", "Open Sans", "ttf/opensans-regular.ttf", "ttf/bold/opensans-bold.ttf", "ttf/italic/opensans-italic.ttf"),
        family("roboto", "Roboto", "ttf/roboto/roboto-regular.ttf", "ttf/roboto/roboto-bold.ttf", "ttf/roboto/roboto-italic.ttf"),
        family("cairo", "Cairo", "ttf/cairo-semibold.ttf", "ttf/bold/cairo-bold.ttf", null),
        family("fjalla", "Fjalla One", "ttf/fjallaone-regular.ttf", null, null),
        family("kurinto", "Kurinto Sans", "ttf/kurintosans-rg.ttf", "ttf/bold/kurintosans-bd.ttf", "ttf/italic/kurintosans-it.ttf"),
        family("noto_jp", "Noto Sans JP", "otf/notosansjp-medium.otf", "otf/notosansjp-bold.otf", null),
        family("noto_kr", "Noto Sans KR", "otf/notosanskr-medium.otf", "otf/notosanskr-bold.otf", null),
        family("noto_tc", "Noto Sans TC", "otf/notosanstc-medium.otf", "otf/notosanstc-bold.otf", null)
    );
    private static volatile int selected = 1;
    private static volatile Runnable invalidateNativeCache = () -> {};
    private ClientFonts() {}
    private static Family family(String id, String name, String regular, String bold, String italic) {
        return new Family(id, name, ROOT + regular, ROOT + (bold == null ? regular : bold), ROOT + (italic == null ? regular : italic));
    }
    public static int selected() { return selected; }
    public static Family current() { return FAMILIES.get(selected); }
    public static void setNativeCacheInvalidator(Runnable invalidator) {
        invalidateNativeCache = invalidator;
    }
    public static void select(int value) {
        int index = value >= 0 && value < FAMILIES.size() ? value : 1;
        if (selected == index) return;
        selected = index;
        invalidateNativeCache.run();
    }
    public static boolean vanilla() { return selected == 1; }
    public static String nativeFont(String namespace, String path) {
        return !vanilla() && namespace.equals("minecraft") && path.equals("default") ? current().id() : null;
    }
}
