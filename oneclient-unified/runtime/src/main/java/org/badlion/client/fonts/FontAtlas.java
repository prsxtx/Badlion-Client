package org.badlion.client.fonts;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.ImageIO;

/** Original Badlion bitmap and matching legacy atlases for the supplied outline fonts. */
public final class FontAtlas {
    private static final Map<String, FontAtlas> CACHE = new ConcurrentHashMap<>();
    private final BufferedImage image;
    private final JsonObject widths;
    public final int cell;
    public final float em, baseline, gameSize;
    public final String id;
    private FontAtlas(String id) {
        this.id = id;
        String root = "assets/badlion_client/textures/font/" + id;
        try (var png = FontAtlas.class.getClassLoader().getResourceAsStream(root + ".png");
             var json = FontAtlas.class.getClassLoader().getResourceAsStream(root + ".json")) {
            if (png == null || json == null) throw new IllegalArgumentException("Missing font atlas " + id);
            image = ImageIO.read(png);
            JsonObject data = new JsonParser().parse(new InputStreamReader(json, StandardCharsets.UTF_8)).getAsJsonObject();
            cell = data.get("cell").getAsInt(); em = data.get("em").getAsFloat();
            baseline = data.get("baseline").getAsFloat(); gameSize = data.get("gameSize").getAsFloat();
            widths = data.getAsJsonObject("widths");
            if (image.getWidth() != cell * 16 || image.getHeight() != cell * 16 || em <= 0) throw new IllegalArgumentException("Invalid font atlas");
        } catch (Exception error) { throw new IllegalStateException("Cannot load client font " + id, error); }
    }
    public static FontAtlas get(String id) { return CACHE.computeIfAbsent(id, FontAtlas::new); }
    public boolean contains(int codepoint) { return codepoint >= 32 && codepoint <= 255 && codepoint != 167; }
    public float advance(int codepoint) {
        var value = widths.get(Integer.toString(codepoint));
        return value == null ? 0 : value.getAsFloat() / em;
    }
    public int gameAdvance(int codepoint) { return Math.max(1, Math.round(advance(codepoint) * gameSize)); }
    public int[] pixels() { return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth()); }
    public byte[] raster(int codepoint, int width, int height) {
        if (!contains(codepoint) || width <= 0 || height <= 0) return new byte[0];
        int index = codepoint - 32, ox = index % 16 * cell, oy = index / 16 * cell;
        byte[] coverage = new byte[width * height];
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
            // Bilinear sampling retains the antialiasing of the supplied high-resolution atlas.
            double sx = (x + .5) * cell / width - .5, sy = (y + .5) * cell / height - .5;
            int x0 = (int)Math.floor(sx), y0 = (int)Math.floor(sy);
            double dx = sx - x0, dy = sy - y0;
            double a = alpha(ox, oy, x0, y0) * (1-dx) * (1-dy) + alpha(ox, oy, x0+1, y0) * dx * (1-dy)
                + alpha(ox, oy, x0, y0+1) * (1-dx) * dy + alpha(ox, oy, x0+1, y0+1) * dx * dy;
            coverage[y * width + x] = (byte)Math.round(a);
        }
        return coverage;
    }
    private int alpha(int ox, int oy, int x, int y) {
        return image.getRGB(ox + Math.max(0,Math.min(cell-1,x)), oy + Math.max(0,Math.min(cell-1,y))) >>> 24;
    }
}
