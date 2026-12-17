package org.badlion.titans.geometry;

/** Mutable parser scratch vector. Kept inside the shared model decoder. */
final class Vector3f {
    float x,y,z;
    Vector3f(float value){this(value,value,value);}Vector3f(float x,float y,float z){this.x=x;this.y=y;this.z=z;}Vector3f(Vector3f v){this(v.x,v.y,v.z);}
    Vector3f min(Vector3f v){x=Math.min(x,v.x);y=Math.min(y,v.y);z=Math.min(z,v.z);return this;}Vector3f max(Vector3f v){x=Math.max(x,v.x);y=Math.max(y,v.y);z=Math.max(z,v.z);return this;}
    Vector3f add(Vector3f v){x+=v.x;y+=v.y;z+=v.z;return this;}Vector3f sub(Vector3f v){x-=v.x;y-=v.y;z-=v.z;return this;}
    Vector3f mul(float scale){return mul(scale,scale,scale);}Vector3f mul(float a,float b,float c){x*=a;y*=b;z*=c;return this;}
    Vector3f cross(Vector3f v){float a=y*v.z-z*v.y,b=z*v.x-x*v.z,c=x*v.y-y*v.x;x=a;y=b;z=c;return this;}
    float lengthSquared(){return x*x+y*y+z*z;}Vector3f normalize(){float length=(float)Math.sqrt(lengthSquared());if(length>0)mul(1/length);return this;}
    Vector3f set(Vector3f v){x=v.x;y=v.y;z=v.z;return this;}boolean isFinite(){return Float.isFinite(x)&&Float.isFinite(y)&&Float.isFinite(z);}
}
