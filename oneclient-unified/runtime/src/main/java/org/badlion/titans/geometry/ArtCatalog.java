package org.badlion.titans.geometry;
// Adapted from Titans (CC0); original geometry and animation formulas.

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Bundled, immutable catalogs. IDs stay stable when new designs are added. */
public final class ArtCatalog {
    public record Part(String model, String texture) { }
    public record Design(String id, String label, String type, String thumbnail,
                         List<Part> parts, List<String> pages, int rows, int width, int height) { }
    public static final List<Design> WINGS = load("wings");
    public static final List<Design> SPRAYS = load("sprays");
    private ArtCatalog() { }
    public static Design wing(String id) { return find(WINGS, id); }
    public static Design spray(String id) { return find(SPRAYS, id); }
    private static Design find(List<Design> designs, String id) { return designs.stream().filter(d -> d.id().equals(id)).findFirst().orElse(null); }
    private static String texture(String path) { return path.indexOf(':') >= 0 ? path : "adin:"+path; }
    private static List<Design> load(String kind) {
        try (var input = Objects.requireNonNull(ArtCatalog.class.getResourceAsStream("/assets/adin/cosmetics/" + kind + ".json"));
             var reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            var designs = new ArrayList<Design>();
            for (var element : new JsonParser().parse(reader).getAsJsonObject().getAsJsonArray("designs")) {
                var o = element.getAsJsonObject(); var parts = new ArrayList<Part>(); var pages = new ArrayList<String>();
                if (o.has("parts")) for (var p : o.getAsJsonArray("parts")) { var part = p.getAsJsonObject(); parts.add(new Part(part.get("model").getAsString(), texture(part.get("texture").getAsString()))); }
                if (o.has("pages")) for (var p : o.getAsJsonArray("pages")) pages.add(texture(p.getAsString()));
                String image = o.get(o.has("thumbnail") ? "thumbnail" : "texture").getAsString();
                designs.add(new Design(o.get("id").getAsString(), o.get("label").getAsString(), o.has("type") ? o.get("type").getAsString() : "spray",
                        texture(image), List.copyOf(parts), List.copyOf(pages), o.has("rows") ? o.get("rows").getAsInt() : 1,
                        o.has("width") ? o.get("width").getAsInt() : 320, o.has("height") ? o.get("height").getAsInt() : 200));
            }
            return List.copyOf(designs);
        } catch (Exception error) { throw new IllegalStateException("Cannot load bundled " + kind, error); }
    }
}
