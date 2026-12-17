package org.badlion.titans.cosmetics;

/** Places the bundled meshes in Minecraft's head space, where y = -0.5 is the top of the head. */
public record HatPlacement(float width, float height, float depth, float y, float z) {
    public static HatPlacement of(String model, boolean head, boolean helmet) {
        if (!head) return new HatPlacement(1, 1, 1, 0, 0);
        // Adin's CosmeticArmorFit applies only the helmet clearance to the original OBJ coordinates.
        return helmet ? new HatPlacement(1.25f, 1.125f, 1.25f, -1f / 32f, 0)
                : new HatPlacement(1, 1, 1, 0, 0);
    }
}
