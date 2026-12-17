package org.badlion.titans;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** IDs and ordinal glyph positions match the Titans rank font exactly. */
public enum Rank {
    USER, INSIDER, MOD, SRMOD, ADMIN, TWITCH, YOUTUBE, BETA, OWNER, VIP, INSIDERPLUS;
    private String label;
    private int color;
    static {
        try (InputStream input = Rank.class.getResourceAsStream("/META-INF/badlion/titans/ranks.json")) {
            if (input == null) throw new IllegalStateException("Missing shared rank catalog");
            JsonObject catalog = new JsonParser().parse(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
            for (JsonElement element : catalog.getAsJsonArray("ranks")) {
                JsonObject entry = element.getAsJsonObject();
                Rank rank = valueOf(entry.get("id").getAsString().toUpperCase(Locale.ROOT));
                rank.label = entry.get("name").getAsString(); rank.color = Integer.parseInt(entry.get("color").getAsString(), 16);
            }
            for (Rank rank : values()) if (rank.label == null) throw new IllegalStateException("Incomplete shared rank catalog");
        } catch (Exception failure) { throw new ExceptionInInitializerError(failure); }
    }
    public String id() { return name().toLowerCase(Locale.ROOT); }
    public String label() { return label; }
    public int color() { return color; }
    public String glyph() { return Character.toString(0xE100 + ordinal()); }
    public String texture() { return "adin:textures/ranks/" + id() + "_nametag.png"; }
    public boolean isAdministrator() { return this == ADMIN || this == OWNER; }
    public boolean canUseStaffCosmetics() { return isAdministrator() || this == SRMOD || this == VIP; }
    public static Rank parse(String value) {
        if (value != null) for (Rank rank : values()) if (rank.id().equals(value)) return rank;
        return USER;
    }
}
