package org.badlion.titans;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.badlion.titans.cosmetics.ObjMesh;
import org.badlion.titans.geometry.ShieldMesh;

/** Load the packaged tiers through the real immutable geometry parsers. */
public final class ModelLodTest {
    public static void main(String[] args) throws Exception {
        int checked = 0, reduced = 0;
        try (var stream = ModelLodTest.class.getResourceAsStream("/assets/adin/models/lod/catalog.json")) {
            if (stream == null) throw new AssertionError("Missing generated LOD catalog");
            var manifest = new JsonParser().parse(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            for (var raw : manifest.getAsJsonArray("models")) {
                var row = raw.getAsJsonObject();
                if (!row.get("reduced").getAsBoolean()) continue;
                String source = row.get("source").getAsString(); int level = row.get("tier").getAsInt();
                require(row.get("maxVertexDisplacement").getAsDouble() <= row.get("bound").getAsDouble() + 1e-9, "unbounded model error");
                if (source.startsWith("wardrobe/")) {
                    String id = "adin:models/" + source;
                    var full = ObjMesh.get(id); var low = ObjMesh.get(id, level);
                    require(!low.vertices().isEmpty() && low.triangles() <= full.triangles(), "invalid tier count " + id);
                    if (low.triangles() < full.triangles()) reduced++;
                    for (int axis = 0; axis < 3; axis++) {
                        final int selected = axis;
                        var a = full.vertices().stream().mapToDouble(v -> selected == 0 ? v.x() : selected == 1 ? v.y() : v.z()).summaryStatistics();
                        var b = low.vertices().stream().mapToDouble(v -> selected == 0 ? v.x() : selected == 1 ? v.y() : v.z()).summaryStatistics();
                        require(Math.abs(a.getMin()-b.getMin()) < 1e-4 && Math.abs(a.getMax()-b.getMax()) < 1e-4, "changed model bounds " + id);
                    }
                    require(low.vertices().stream().allMatch(v -> Float.isFinite(v.u()) && Float.isFinite(v.v()) && Float.isFinite(v.nx())), "nonfinite tier");
                    checked++;
                } else if (source.startsWith("cosmetic/shield/")) {
                    String model = source.substring("cosmetic/shield/".length(), source.length()-4);
                    if (ShieldMesh.MODELS.contains(model)) {
                        var full = ShieldMesh.get(model); var low = ShieldMesh.get(model, level);
                        require(low.triangles() > 0 && low.triangles() <= full.triangles(), "invalid shield tier " + model);
                        checked++; if (low.triangles() < full.triangles()) reduced++;
                    }
                }
            }
        }
        require(checked > 0 && reduced > 0, "No useful packaged tiers were loaded");
        System.out.println("MODEL_LOD_PASS checked=" + checked + " reduced=" + reduced);
    }
    private static void require(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
