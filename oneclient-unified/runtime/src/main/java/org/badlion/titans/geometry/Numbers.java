package org.badlion.titans.geometry;
final class Numbers {
    static int clamp(int value,int min,int max){return Math.max(min,Math.min(max,value));}
    static float clamp(float value,float min,float max){return Math.max(min,Math.min(max,value));}
    static double clamp(double value,double min,double max){return Math.max(min,Math.min(max,value));}
}
