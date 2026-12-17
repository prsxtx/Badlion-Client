package org.badlion.titans.geometry;

import java.awt.image.BufferedImage;
import java.io.*;
import javax.imageio.ImageIO;

/** CPU-only ARGB surface for the reference artwork generators; never owns a GPU resource. */
public final class NativeImage implements AutoCloseable {
    private final BufferedImage image;
    public NativeImage(int width,int height,boolean alpha){if(width<=0||height<=0||(long)width*height>16_777_216)throw new IllegalArgumentException("Artwork image budget");image=new BufferedImage(width,height,BufferedImage.TYPE_INT_ARGB);}
    private NativeImage(BufferedImage image){if(image==null||(long)image.getWidth()*image.getHeight()>16_777_216)throw new IllegalArgumentException("Artwork image budget");this.image=image;}
    public static NativeImage read(InputStream input)throws IOException{return new NativeImage(ImageIO.read(input));}
    public int getWidth(){return image.getWidth();}public int getHeight(){return image.getHeight();}
    public int getPixel(int x,int y){return image.getRGB(x,y);}public void setPixel(int x,int y,int color){image.setRGB(x,y,color);}
    public BufferedImage image(){return image;}
    @Override public void close(){image.flush();}
}
