package org.oneclient.unified.runtime;

import java.util.Map;
import java.util.Properties;
import java.util.HashMap;
import java.io.InputStreamReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Product names at presentation boundaries. Never use for IDs, paths or stored values. */
public final class DisplayBranding {
    private DisplayBranding() {}

    private static final Map<String, String> NAMES = names();
    private static final Pattern PRODUCT = Pattern.compile(
        "(?<![\\p{L}\\p{N}_])(?:" + NAMES.keySet().stream().sorted((a, b) -> Integer.compare(b.length(), a.length()))
            .map(Pattern::quote).collect(Collectors.joining("|")) + ")(?![\\p{L}\\p{N}_])");

    private static Map<String, String> names() {
        Properties properties = new Properties();
        try (var input = DisplayBranding.class.getResourceAsStream("/META-INF/badlion/display-names.properties")) {
            if (input == null) throw new IllegalStateException("Missing Badlion display names");
            properties.load(new InputStreamReader(input, StandardCharsets.UTF_8));
        } catch (IOException error) { throw new IllegalStateException("Cannot load Badlion display names", error); }
        Map<String, String> names = new HashMap<>();
        properties.forEach((key, value) -> names.put(key.toString(), value.toString()));
        return Map.copyOf(names);
    }

    public static String text(String value) {
        if (value == null || value.isEmpty()) return value;
        value = value.replace("Poly+ (PolyPlus)", "Badlion Client");
        Matcher matcher = PRODUCT.matcher(value);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            // A support URL or a path in a diagnostic must continue to point to the real location.
            int start = matcher.start(), end = matcher.end();
            int tokenStart = start, tokenEnd = end;
            while (tokenStart > 0 && !Character.isWhitespace(value.charAt(tokenStart - 1))) tokenStart--;
            while (tokenEnd < value.length() && !Character.isWhitespace(value.charAt(tokenEnd))) tokenEnd++;
            String token = value.substring(tokenStart, tokenEnd);
            boolean technical = token.contains("://") || token.contains("\\") || token.contains("/")
                || token.contains("org.polyfrost.") || token.endsWith(".json") || token.endsWith(".jar");
            matcher.appendReplacement(result, Matcher.quoteReplacement(technical ? matcher.group() : NAMES.get(matcher.group())));
        }
        matcher.appendTail(result);
        return result.toString();
    }
}
