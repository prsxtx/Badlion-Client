package org.badlion.titans.geometry;

import java.util.*;

/** Bounded immutable output accepted by legacy and modern adapters alike. Colors retain alpha. */
public final class MeshBuffer {
    public static final String WHITE="adin:textures/wardrobe/white.png";
    public record Vertex(Vec3 position,float u,float v){}
    public record Face(String texture,Vertex a,Vertex b,Vertex c,Vertex d,int color){}
    private final List<Face> faces=new ArrayList<>();
    public void quad(PoseStack pose,String texture,Vec3 a,Vec3 b,Vec3 c,Vec3 d,float[] uv,int color){
        face(texture,new Vertex(pose.transform(a),uv[0],uv[1]),new Vertex(pose.transform(b),uv[2],uv[3]),new Vertex(pose.transform(c),uv[4],uv[5]),new Vertex(pose.transform(d),uv[6],uv[7]),color);
    }
    public void face(String texture,Vertex a,Vertex b,Vertex c,Vertex d,int color){
        org.badlion.titans.cosmetics.CosmeticCatalog.resource(texture);
        if(faces.size()>=25000)throw new IllegalStateException("Cosmetic face budget");
        for(Vertex vertex:List.of(a,b,c,d))if(!Float.isFinite(vertex.u)||!Float.isFinite(vertex.v))throw new IllegalArgumentException("Nonfinite UV");
        faces.add(new Face(texture,a,b,c,d,color));
    }
    public List<Face> faces(){return List.copyOf(faces);}
    public void cube(PoseStack pose,String texture,double x,double y,double z,double sx,double sy,double sz,int color){
        Vec3[] p={new Vec3(x,y,z),new Vec3(x+sx,y,z),new Vec3(x+sx,y+sy,z),new Vec3(x,y+sy,z),new Vec3(x,y,z+sz),new Vec3(x+sx,y,z+sz),new Vec3(x+sx,y+sy,z+sz),new Vec3(x,y+sy,z+sz)};
        int[][] sides={{0,3,2,1},{5,6,7,4},{0,4,7,3},{1,2,6,5},{0,1,5,4},{3,7,6,2}};
        for(int[] f:sides)quad(pose,texture,p[f[0]],p[f[1]],p[f[2]],p[f[3]],new float[]{0,0,0,1,1,1,1,0},color);
    }
}
