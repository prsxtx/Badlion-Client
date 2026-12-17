package org.badlion.titans.geometry;
final class Colors {
    static int lerp(int a,int b,float amount){return 0xff000000|mix(a>>16&255,b>>16&255,amount)<<16|mix(a>>8&255,b>>8&255,amount)<<8|mix(a&255,b&255,amount);}
    static int mix(int a,int b,double amount){double t=Math.max(0,Math.min(1,amount));return ((int)((a>>16&255)*(1-t)+(b>>16&255)*t))<<16|((int)((a>>8&255)*(1-t)+(b>>8&255)*t))<<8|(int)((a&255)*(1-t)+(b&255)*t);}
    private static int mix(int a,int b,float t){return Math.round(a+(b-a)*Math.max(0,Math.min(1,t)));}
}
