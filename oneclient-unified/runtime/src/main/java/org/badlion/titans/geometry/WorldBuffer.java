package org.badlion.titans.geometry;

import java.util.*;

/** Rendering-only subset of the reference world buffer, with explicit size budgets. */
public final class WorldBuffer {
    public record Line(Vec3 from,Vec3 to,int color,float width){}
    public record Quad(Vec3 a,Vec3 b,Vec3 c,Vec3 d,int color){}
    public record TextureVertex(Vec3 position,float u,float v){}
    public record TexturedQuad(String texture,TextureVertex a,TextureVertex b,TextureVertex c,TextureVertex d,int color){}
    private final List<Line> lines=new ArrayList<>();private final List<Quad> quads=new ArrayList<>();private final List<TexturedQuad> textured=new ArrayList<>();
    public void cosmeticLine(Vec3 from,Vec3 to,int color,float width){budget();lines.add(new Line(from,to,color,width));}
    public void cosmeticQuad(Vec3 a,Vec3 b,Vec3 c,Vec3 d,int color){budget();quads.add(new Quad(a,b,c,d,color));}
    public void texturedQuad(String texture,TextureVertex a,TextureVertex b,TextureVertex c,TextureVertex d,int color){budget();textured.add(new TexturedQuad(texture,a,b,c,d,color));}
    public List<Line> lines(){return List.copyOf(lines);}public List<Quad> quads(){return List.copyOf(quads);}public List<TexturedQuad> textured(){return List.copyOf(textured);}
    private void budget(){if(lines.size()+quads.size()+textured.size()>=25000)throw new IllegalStateException("Wing geometry budget");}
}
