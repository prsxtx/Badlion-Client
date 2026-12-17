package org.badlion.titans.geometry;

import com.google.gson.JsonObject;
import java.util.List;

/** Adin block-face fitting and decal coordinates. Face indices use Minecraft's DOWN, UP, NORTH, SOUTH, WEST, EAST order. */
public record SpraySurface(int bx,int by,int bz,int face,double cx,double cy,double cz,double size,int rotation) {
    public record Box(double minX,double minY,double minZ,double maxX,double maxY,double maxZ) {}
    public SpraySurface {
        if(face<0||face>5||rotation<0||rotation>3||!Double.isFinite(cx+cy+cz+size)||cx<0||cx>1||cy<0||cy>1||cz<0||cz>1
                ||size<.05||size>.95||Math.abs((long)bx)>30_000_000||Math.abs((long)bz)>30_000_000||Math.abs((long)by)>4096)
            throw new IllegalArgumentException("Invalid spray surface");
    }
    public static SpraySurface fit(int bx,int by,int bz,int face,Vec3 hit,List<Box> boxes) {
        var p=hit.add(-bx,-by,-bz);
        for(var b:boxes) {
            double coordinate=face<2?p.y:face<4?p.z:p.x;
            double boundary=switch(face){case 0->b.minY;case 1->b.maxY;case 2->b.minZ;case 3->b.maxZ;case 4->b.minX;case 5->b.maxX;default->throw new IllegalArgumentException("Block face");};
            if(Math.abs(coordinate-boundary)>.015||p.x<b.minX-.01||p.x>b.maxX+.01||p.y<b.minY-.01||p.y>b.maxY+.01||p.z<b.minZ-.01||p.z>b.maxZ+.01)continue;
            double width=face>=4?b.maxZ-b.minZ:b.maxX-b.minX,height=face<2?b.maxZ-b.minZ:b.maxY-b.minY;
            double size=Math.min(.95,Math.min(width,height)-.02);
            if(size<.05)continue;
            double x=face>=4?boundary:(b.minX+b.maxX)/2,y=face<2?boundary:(b.minY+b.maxY)/2,z=face>=2&&face<4?boundary:(b.minZ+b.maxZ)/2;
            return new SpraySurface(bx,by,bz,face,x,y,z,size,0);
        }
        return null;
    }
    public Vec3 center(){return new Vec3(bx+cx,by+cy,bz+cz);}
    public JsonObject json(String design,String nonce) {
        var b=new JsonObject();b.addProperty("nonce",nonce);b.addProperty("design",design);
        b.addProperty("bx",bx);b.addProperty("by",by);b.addProperty("bz",bz);b.addProperty("face",face);
        b.addProperty("cx",cx);b.addProperty("cy",cy);b.addProperty("cz",cz);b.addProperty("size",size);b.addProperty("rotation",rotation);return b;
    }
    public static SpraySurface parse(JsonObject b) {
        return new SpraySurface(b.get("bx").getAsInt(),b.get("by").getAsInt(),b.get("bz").getAsInt(),b.get("face").getAsInt(),
                b.get("cx").getAsDouble(),b.get("cy").getAsDouble(),b.get("cz").getAsDouble(),b.get("size").getAsDouble(),b.get("rotation").getAsInt());
    }
    public void render(WorldBuffer buffer,ArtCatalog.Design design,String texture,int color) {
        Vec3 normal=switch(face){case 0->new Vec3(0,-1,0);case 1->new Vec3(0,1,0);case 2->new Vec3(0,0,-1);case 3->new Vec3(0,0,1);case 4->new Vec3(-1,0,0);default->new Vec3(1,0,0);};
        var up=face<2?new Vec3(0,0,face==1?-1:1):new Vec3(0,1,0);var right=up.cross(normal);
        for(int i=0;i<rotation;i++){var old=right;right=up;up=old.scale(-1);}
        var c=center().add(normal.scale(.004));double aspect=design.width()/(double)design.height();
        var w=right.scale(size*.5*Math.min(1,aspect));var h=up.scale(size*.5*Math.min(1,1/aspect));
        buffer.texturedQuad(texture,new WorldBuffer.TextureVertex(c.subtract(w).add(h),0,0),
                new WorldBuffer.TextureVertex(c.subtract(w).subtract(h),0,1),new WorldBuffer.TextureVertex(c.add(w).subtract(h),1,1),
                new WorldBuffer.TextureVertex(c.add(w).add(h),1,0),color);
    }
}
