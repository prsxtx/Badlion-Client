package org.badlion.titans.geometry;

/** Small immutable model-space vector; no Minecraft types cross the shared geometry boundary. */
public final class Vec3 {
    public static final Vec3 ZERO=new Vec3(0,0,0);
    public final double x,y,z;
    public Vec3(double x,double y,double z){if(!Double.isFinite(x)||!Double.isFinite(y)||!Double.isFinite(z))throw new IllegalArgumentException("Nonfinite geometry");this.x=x;this.y=y;this.z=z;}
    public Vec3 add(Vec3 v){return add(v.x,v.y,v.z);}
    public Vec3 add(double xx,double yy,double zz){return new Vec3(x+xx,y+yy,z+zz);}
    public Vec3 subtract(Vec3 v){return add(-v.x,-v.y,-v.z);}
    public Vec3 scale(double scale){return new Vec3(x*scale,y*scale,z*scale);}
    public Vec3 cross(Vec3 v){return new Vec3(y*v.z-z*v.y,z*v.x-x*v.z,x*v.y-y*v.x);}
    public double length(){return Math.sqrt(x*x+y*y+z*z);}
    public Vec3 normalize(){double l=length();return l<1e-12?ZERO:scale(1/l);}
}
