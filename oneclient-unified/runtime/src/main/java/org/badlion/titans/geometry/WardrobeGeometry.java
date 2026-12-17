package org.badlion.titans.geometry;

/** Adapter for the original CC0 Titans procedural pets. Lighting is supplied by the game renderer. */
final class WardrobeGeometry {
    private WardrobeGeometry(){}
    static int multiply(int a,int b){return ((a>>>24)*(b>>>24)/255)<<24|((a>>16&255)*(b>>16&255)/255)<<16|((a>>8&255)*(b>>8&255)/255)<<8|(a&255)*(b&255)/255;}
    static void cube(PoseStack pose,MeshBuffer out,float x,float y,float z,float sx,float sy,float sz,int color,int light){cube(pose,out,MeshBuffer.WHITE,x,y,z,sx,sy,sz,color,light);}
    static void cube(PoseStack pose,MeshBuffer out,String texture,float x,float y,float z,float sx,float sy,float sz,int color,int light){out.cube(pose,texture,x,y,z,sx,sy,sz,color);}
    static void quad(PoseStack pose,MeshBuffer out,Vec3 a,Vec3 b,Vec3 c,Vec3 d,float[] uv,int color,int light,boolean flip){out.quad(pose,MeshBuffer.WHITE,a,b,c,d,uv,color);}
}
