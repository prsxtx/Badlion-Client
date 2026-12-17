package org.polyfrost.polyplus.client.resourcepack;

import java.util.Locale;
import java.util.regex.Pattern;

/** Search display names and filenames without Minecraft color codes. */
public final class ResourcePackSearch {
    private static final Pattern FORMATTING = Pattern.compile("(?i)\u00a7[0-9A-FK-OR]");

    private ResourcePackSearch() {}

    public static boolean matches(String name, String query) {
        return normalize(name).contains(normalize(query).strip());
    }

    private static String normalize(String value) {
        return FORMATTING.matcher(value == null ? "" : value).replaceAll("").toLowerCase(Locale.ROOT);
    }
}
