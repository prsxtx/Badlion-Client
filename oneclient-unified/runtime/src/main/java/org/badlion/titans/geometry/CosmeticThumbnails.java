package org.badlion.titans.geometry;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.badlion.titans.cosmetics.CosmeticCatalog;
import org.badlion.titans.cosmetics.ObjMesh;

/** Draws small stills from the same bundled artwork and geometry used in the world. */
public final class CosmeticThumbnails {
    private static final int SIZE = 128;

    private CosmeticThumbnails() {}

    public static byte[] png(String kind, String id) throws IOException {
        if(org.badlion.titans.cosmetics.StaffCosmetics.privateId(id))return org.badlion.titans.cosmetics.StaffCosmetics.preview(kind,id);
        var entry = CosmeticCatalog.get(kind, id);
        if (entry == null) return null;
        BufferedImage image = switch (kind) {
            case "cape" -> cape(id);
            case "shield" -> shield(id);
            case "hat" -> render(hat(entry), 2.82, .18, true, null);
            case "wings" -> wings(id);
            case "companion" -> render(AppearanceGeometry.pet(id, .7, -1, false, false, false), 2.82, .18, true, null);
            case "sword", "bow" -> render(ItemGeometry.mesh(kind, id, "diamond", kind.equals("bow") ? 1 : 0,
                0, 0xffffff, true), .25, -.12, false, null);
            case "emote" -> render(emote(id), 2.8, .12, true, null);
            case "spray" -> {
                var design=ArtCatalog.spray(id);
                BufferedImage frame=design==null?null:SprayArt.frame(design,0);
                yield design==null?null:frame!=null?frame:texture(design.thumbnail());
            }
            default -> null;
        };
        if (image == null) return null;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(fit(image), "png", bytes);
        return bytes.toByteArray();
    }

    public static boolean animated(String kind, String id) {
        var entry = CosmeticCatalog.get(kind, id);
        return entry != null && (entry.frames().size() > 1
            || id.equals("adin_animated") || List.of("emote", "wings", "companion").contains(kind)
            || (kind.equals("sword") || kind.equals("bow")) && ItemGeometry.frames(entry) > 1);
    }

    private static BufferedImage cape(String id) throws IOException {
        BufferedImage atlas = CapeFrames.thumbnailFrame("cape", id);
        if (atlas == null) return null;
        int scale = atlas.getWidth() / 64;
        return atlas.getSubimage(scale, scale, 10 * scale, 16 * scale);
    }

    private static BufferedImage shield(String id) throws IOException {
        BufferedImage atlas = CapeFrames.thumbnailFrame("shield", id);
        String model = CapeFrames.shieldModel(id);
        return atlas == null || model == null ? null
            : render(ShieldMesh.get(model).geometry(MeshBuffer.WHITE), 2.9, .08, true, atlas);
    }

    private static BufferedImage wings(String id) throws IOException {
        var design = ArtCatalog.wing(id);
        return design != null ? texture(design.thumbnail())
            : render(AppearanceGeometry.wings(id, .7), Math.PI, 0, true, null);
    }

    private static BufferedImage texture(String id) throws IOException {
        try (var input = CosmeticThumbnails.class.getResourceAsStream(CosmeticCatalog.resource(id))) {
            if (input == null) throw new IOException("Missing cosmetic artwork: " + id);
            BufferedImage image = ImageIO.read(input);
            if (image == null) throw new IOException("Invalid cosmetic artwork: " + id);
            return image;
        }
    }

    private static BufferedImage fit(BufferedImage source) {
        if (source.getWidth() <= SIZE && source.getHeight() <= SIZE) return source;
        double scale = SIZE / (double) Math.max(source.getWidth(), source.getHeight());
        var output = new BufferedImage(Math.max(1, (int) Math.round(source.getWidth() * scale)),
            Math.max(1, (int) Math.round(source.getHeight() * scale)), BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = output.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(source, 0, 0, output.getWidth(), output.getHeight(), null);
        } finally {
            graphics.dispose();
        }
        return output;
    }

    private static MeshBuffer hat(CosmeticCatalog.Entry entry) {
        var mesh = new MeshBuffer();
        if (entry.model() == null || entry.frames().isEmpty()) return mesh;
        var vertices = ObjMesh.get(entry.model()).vertices();
        for (int i = 0; i < vertices.size(); i += 4) {
            mesh.face(entry.frames().get(0), vertex(vertices.get(i)), vertex(vertices.get(i + 1)),
                vertex(vertices.get(i + 2)), vertex(vertices.get(i + 3)), -1);
        }
        return mesh;
    }

    private static MeshBuffer.Vertex vertex(ObjMesh.Vertex value) {
        return new MeshBuffer.Vertex(new Vec3(value.x(), value.y(), value.z()), value.u(), value.v());
    }

    private static MeshBuffer emote(String id) {
        var pose = new PoseStack();
        var mesh = new MeshBuffer();
        var rotations = EmoteClips.sample(id, 840);
        pose.pushPose();
        rotate(pose, rotations, "head");
        mesh.cube(pose, MeshBuffer.WHITE, -.25, -.5, -.25, .5, .5, .5, 0xffbf8c65);
        mesh.cube(pose, MeshBuffer.WHITE, -.25, -.5, -.255, .5, .115, .51, 0xff644230);
        for (double x : new double[]{-.15, .06}) {
            mesh.cube(pose, MeshBuffer.WHITE, x, -.28, -.258, .09, .055, .006, 0xfffaf3e7);
            mesh.cube(pose, MeshBuffer.WHITE, x + .036, -.28, -.262, .046, .055, .004, 0xff4f5576);
        }
        pose.popPose();
        pose.pushPose();
        rotate(pose, rotations, "body");
        mesh.cube(pose, MeshBuffer.WHITE, -.25, 0, -.125, .5, .75, .25, 0xff32a9ad);
        pose.popPose();
        for (int side : new int[]{-1, 1}) {
            pose.pushPose();
            pose.translate(side * .375, .11, 0);
            rotate(pose, rotations, side < 0 ? "rightArm" : "leftArm");
            mesh.cube(pose, MeshBuffer.WHITE, -.125, -.11, -.125, .25, .27, .25, 0xff32a9ad);
            mesh.cube(pose, MeshBuffer.WHITE, -.125, .16, -.125, .25, .48, .25, 0xffbf8c65);
            pose.popPose();
            pose.pushPose();
            pose.translate(side * .125, .75, 0);
            rotate(pose, rotations, side < 0 ? "rightLeg" : "leftLeg");
            mesh.cube(pose, MeshBuffer.WHITE, -.125, 0, -.125, .25, .60, .25, 0xff514e9b);
            mesh.cube(pose, MeshBuffer.WHITE, -.125, .60, -.125, .25, .15, .25, 0xff4d4e56);
            pose.popPose();
        }
        return mesh;
    }

    private static void rotate(PoseStack pose, List<EmoteClips.Rotation> rotations, String bone) {
        for (String axis : List.of("zRot", "yRot", "xRot")) {
            for (var rotation : rotations) {
                if (!rotation.bone().equals(bone) || !rotation.axis().equals(axis)) continue;
                Axis direction = switch (axis) { case "xRot" -> Axis.XP; case "yRot" -> Axis.YP; default -> Axis.ZP; };
                pose.mulPose(direction.rotation(rotation.value()));
            }
        }
    }

    private record Point(double x, double y, double z, float u, float v) {
        Point screen(double cx, double cy, double scale) {
            return new Point((x - cx) * scale + SIZE / 2., (y - cy) * scale + SIZE / 2., z, u, v);
        }
    }
    private record Surface(Point a, Point b, Point c, Point d, String texture, int color, double shade) {}

    private static Point project(MeshBuffer.Vertex vertex, PoseStack camera) {
        Vec3 point = camera.transform(vertex.position());
        return new Point(point.x, point.y, point.z, vertex.u(), vertex.v());
    }

    private static BufferedImage render(MeshBuffer mesh, double yaw, double pitch, boolean down,
                                        BufferedImage override) throws IOException {
        var camera = new PoseStack();
        camera.scale(1, down ? 1 : -1, 1);
        camera.mulPose(Axis.XP.rotation((float) pitch));
        camera.mulPose(Axis.YP.rotation((float) yaw));
        var faces = new ArrayList<Surface>();
        double left = Double.POSITIVE_INFINITY, right = Double.NEGATIVE_INFINITY;
        double top = Double.POSITIVE_INFINITY, bottom = Double.NEGATIVE_INFINITY;
        for (var face : mesh.faces()) {
            Point a = project(face.a(), camera), b = project(face.b(), camera);
            Point c = project(face.c(), camera), d = project(face.d(), camera);
            for (Point point : List.of(a, b, c, d)) {
                left = Math.min(left, point.x); right = Math.max(right, point.x);
                top = Math.min(top, point.y); bottom = Math.max(bottom, point.y);
            }
            var normal = new Vec3(b.x-a.x, b.y-a.y, b.z-a.z)
                .cross(new Vec3(c.x-a.x, c.y-a.y, c.z-a.z)).normalize();
            double shade = .66 + .34 * Math.abs(.32 * normal.x - .55 * normal.y + .77 * normal.z);
            faces.add(new Surface(a, b, c, d, face.texture(), face.color(), shade));
        }
        if (faces.isEmpty() || Math.max(right-left, bottom-top) < 1e-6) return null;
        double cx = (left + right) / 2, cy = (top + bottom) / 2;
        double scale = (SIZE - 14.) / Math.max(right-left, bottom-top);
        int[] pixels = new int[SIZE * SIZE];
        double[] depth = new double[pixels.length];
        Arrays.fill(depth, Double.NEGATIVE_INFINITY);
        Map<String, BufferedImage> textures = new HashMap<>();
        for (Surface face : faces) {
            BufferedImage art = override;
            if (art == null) {
                art = textures.get(face.texture);
                if (art == null) { art = texture(face.texture); textures.put(face.texture, art); }
            }
            Point a = face.a.screen(cx, cy, scale), b = face.b.screen(cx, cy, scale);
            Point c = face.c.screen(cx, cy, scale), d = face.d.screen(cx, cy, scale);
            triangle(pixels, depth, art, face, a, b, c);
            triangle(pixels, depth, art, face, a, c, d);
        }
        var image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, SIZE, SIZE, pixels, 0, SIZE);
        return image;
    }

    private static double edge(Point a, Point b, double x, double y) {
        return (x-a.x) * (b.y-a.y) - (y-a.y) * (b.x-a.x);
    }

    private static void triangle(int[] pixels, double[] depth, BufferedImage texture, Surface face,
                                 Point a, Point b, Point c) {
        double area = edge(a, b, c.x, c.y);
        if (Math.abs(area) < 1e-8) return;
        int left = Math.max(0, (int) Math.floor(Math.min(a.x, Math.min(b.x, c.x))));
        int right = Math.min(SIZE-1, (int) Math.ceil(Math.max(a.x, Math.max(b.x, c.x))));
        int top = Math.max(0, (int) Math.floor(Math.min(a.y, Math.min(b.y, c.y))));
        int bottom = Math.min(SIZE-1, (int) Math.ceil(Math.max(a.y, Math.max(b.y, c.y))));
        for (int y = top; y <= bottom; y++) for (int x = left; x <= right; x++) {
            double wa = edge(b, c, x+.5, y+.5)/area, wb = edge(c, a, x+.5, y+.5)/area, wc = 1-wa-wb;
            if (wa < -1e-5 || wb < -1e-5 || wc < -1e-5) continue;
            int index = y*SIZE+x;
            double z = wa*a.z + wb*b.z + wc*c.z;
            if (z < depth[index]) continue;
            int u = Math.min(texture.getWidth()-1, Math.max(0, (int)((wa*a.u+wb*b.u+wc*c.u)*texture.getWidth())));
            int v = Math.min(texture.getHeight()-1, Math.max(0, (int)((wa*a.v+wb*b.v+wc*c.v)*texture.getHeight())));
            int pixel = WardrobeGeometry.multiply(texture.getRGB(u, v), face.color);
            if (pixel >>> 24 < 20) continue;
            double shade = face.shade;
            pixels[index] = (pixel & 0xff000000) | (int)((pixel >> 16 & 255)*shade) << 16
                | (int)((pixel >> 8 & 255)*shade) << 8 | (int)((pixel & 255)*shade);
            depth[index] = z;
        }
    }
}
