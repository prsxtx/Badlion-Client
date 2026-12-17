package org.polyfrost.polyplus.client;

import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import org.apache.logging.log4j.LogManager;

/** Reports the joined world, rather than an attempted connection, to the launcher. */
public final class DiscordStateReporter {
    private static long checked;
    private static String previous;
    private DiscordStateReporter() {}

    public static void update() {
        long now = System.nanoTime();
        if (now - checked < 1_000_000_000L) return;
        checked = now;
        Minecraft mc = Minecraft.getInstance();
        String address = null;
        //? if > 1.8.9 {
        if (mc.level != null && mc.getSingleplayerServer() == null && mc.getCurrentServer() != null)
            address = mc.getCurrentServer().ip;
        //?} else {
        /*if (mc.world != null && mc.getServer() == null && mc.getCurrentServerEntry() != null)
            address = mc.getCurrentServerEntry().ip;
        *///?}
        JsonObject state = new JsonObject();
        state.addProperty("server", address);
        String value = state.toString();
        if (!value.equals(previous)) {
            previous = value;
            LogManager.getLogger("BadlionRPC").info("BADLION_RPC_STATE " + value);
        }
    }
}
