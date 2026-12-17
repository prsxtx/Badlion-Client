package org.polyfrost.polyplus.client.gui;

public final class GameMenuColors {
    public static final int PANEL = 0xF01B202A;
    public static final int BORDER = 0xFF444E5E;
    public static final int TEXT = 0xFFF7F9FC;
    public static final int MUTED = 0xFFB8C2D0;
    public static final int BLUE = 0xFF59C7EC;

    public enum Action { STANDARD, PRIMARY, EXIT }

    private GameMenuColors() {}

    public static Action action(String translationKey) {
        return switch (translationKey) {
            case "selectServer.select", "menu.returnToGame" -> Action.PRIMARY;
            case "selectServer.delete", "menu.disconnect", "menu.returnToMenu" -> Action.EXIT;
            default -> Action.STANDARD;
        };
    }

    public static int surface(Action action, boolean active, boolean highlighted) {
        if (!active) return 0xED192332;
        return switch (action) {
            case STANDARD -> highlighted ? 0xFF35465A : 0xFF283343;
            case PRIMARY -> highlighted ? 0xFF136B8D : 0xFF12516F;
            case EXIT -> highlighted ? 0xFF623748 : 0xFF3B2A38;
        };
    }

    public static int outline(Action action, boolean active, boolean highlighted) {
        if (!active) return 0xFF313E51;
        return switch (action) {
            case STANDARD -> highlighted ? BLUE : BORDER;
            case PRIMARY -> highlighted ? 0xFFAAEBFF : 0xFF2CADDC;
            case EXIT -> highlighted ? 0xFFF9A8AF : 0xFFBC6C78;
        };
    }
}
