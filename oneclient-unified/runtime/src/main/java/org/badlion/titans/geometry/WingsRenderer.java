package org.badlion.titans.geometry;
// Adapted from Titans (CC0); original geometry and animation formulas.

import java.util.Arrays;

/** Original articulated feather, dragon and fae meshes; no external texture downloads. */
public final class WingsRenderer {
    private static final int[][] COLORS = {{0x171922,0x697385},{0xEAB345,0xFFF5CC},{0x55B8D7,0xE3FAFF},
            {0x6C1027,0xF45B65},{0x6A36B9,0xDAA7FF},{0x176F56,0xAAEBA4}};
    private WingsRenderer() { }
    public static void geometry(WorldBuffer buffer,String id,Vec3 origin,Vec3 right,Vec3 back,double t,double flap,int size){
        if(SeasonalWings.render(buffer,id,origin,right,back,t,flap,size))return;
        if(AtelierWings.render(buffer,id,origin,right,back,t,flap,size))return;
        int style=ArtCatalog.WINGS.stream().map(ArtCatalog.Design::id).toList().indexOf(id);if(style<0)return;
        style=switch(id){case "titans_royal"->1;case "titans_eclipse"->4;case "titans_verdant"->5;case "titans_astral"->2;default->style;};
            var imported = ArtCatalog.wing(id);
            if (imported != null && !imported.type().equals("procedural")) {
                ImportedWings.render(buffer, imported, origin, right, back, t, flap, size);
                return;
            }
            for (int side : new int[]{-1, 1}) {
                int feathers = style == 3 ? 8 : style >= 4 ? 12 : 18;
                for (int i = 0; i < feathers; i++) {
                    double f = i / (double)feathers;
                    double outerX = style >= 4 ? .6 + Math.sin(f * Math.PI) * .85 : .5 + (1 - f) * 1.05;
                    double outerY = style >= 4 ? .75 - f * 1.65 : .65 - f * 1.3;
                    double rootX = .14 + f * .40, rootY = .20 - f * .60;
                    double width = style == 3 ? .23 : .10;
                    if (style < 3) {
                        rootX = .18 + f * 1.15; rootY = .12 + Math.sin(f * Math.PI * .85) * .58;
                        outerX = rootX + .15 + f * .30; outerY = rootY - .45 - f * .42;
                    }
                    double bend = flap * outerX;
                    var a = point(origin, right, back, side * (rootX - (style < 3 ? .08 : 0)), rootY, style < 3 ? flap * rootX * .6 : .02, size);
                    var b = point(origin, right, back, side * (style < 3 ? rootX + .10 : outerX), style < 3 ? rootY + .025 : outerY, style < 3 ? flap * rootX * .6 : bend, size);
                    var c = point(origin, right, back, side * outerX, outerY - (style < 3 ? 0 : width), bend + .04, size);
                    var d = point(origin, right, back, side * (style < 3 ? outerX - .09 : rootX + .08), style < 3 ? outerY - .04 : rootY - .17, style < 3 ? bend : .04, size);
                    int rgb = Colors.lerp(0xFF000000 | COLORS[style][0], 0xFF000000 | COLORS[style][1], (float)(.25 + f * .7));
                    buffer.cosmeticQuad(a, b, c, d, rgb);
                    buffer.cosmeticQuad(d, c, b, a, rgb);
                    buffer.cosmeticLine(b, c, 0xFF000000 | COLORS[style][1], 1);
                    if (style < 3) buffer.cosmeticLine(c, d, 0xFF000000 | COLORS[style][0], 1);
                }
            }
    }
    private static Vec3 point(Vec3 origin, Vec3 right, Vec3 back, double x, double y, double z, int size) {
        double scale = size / 100.0;
        return origin.add(right.scale(x * scale)).add(back.scale(z * scale)).add(0, y * scale, 0);
    }
}
