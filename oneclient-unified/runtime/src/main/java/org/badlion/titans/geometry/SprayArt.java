package org.badlion.titans.geometry;

import java.awt.image.BufferedImage;

/** The original 10 FPS seasonal and premium spray artwork from Adin. */
public final class SprayArt {
    private SprayArt() {}
    public static BufferedImage frame(ArtCatalog.Design design,double time) {
        if(design.type().equals("seasonal")) {
            var image=new NativeImage(160,256,true);
            SetArtwork.paint(design.id().substring(8),image,0,0,160,256,time);
            return image.image();
        }
        if(!design.type().equals("premium"))return null;
        int primary=switch(design.id()){case "premium_royal"->0xEAC45A;case "premium_eclipse"->0xB98AFF;case "premium_verdant"->0x6ED69D;default->0x8CC9FF;};
        int rays=design.id().equals("premium_royal")?5:design.id().equals("premium_verdant")?6:8;
        var image=new BufferedImage(128,128,BufferedImage.TYPE_INT_ARGB);
        for(int y=0;y<128;y++)for(int x=0;x<128;x++) {
            double dx=(x-63.5)/64,dy=(y-63.5)/64,r=Math.hypot(dx,dy),a=Math.atan2(dy,dx);
            double line=Math.max(0,1-Math.abs(r-.72)*80),star=.38+.15*Math.cos(a*rays+time);
            line=Math.max(line,Math.max(0,1-Math.abs(r-star)*70));
            image.setRGB(x,y,(int)(Math.min(line,1)*240)<<24|Colors.mix(primary,0xFFFFFF,.3+.2*Math.sin(time+a)));
        }
        return image;
    }
}
