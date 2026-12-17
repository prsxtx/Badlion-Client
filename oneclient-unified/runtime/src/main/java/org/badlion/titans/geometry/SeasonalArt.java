package org.badlion.titans.geometry;
// Adapted from Titans (CC0); original geometry and animation formulas.
import java.util.*;
/** Falling flakes and timed firework bursts, shared across capes, shields and wall art. */
public final class SeasonalArt {
    private static void pixel(NativeImage image,int x,int y,int x0,int y0,int w,int h,int color){if(x>=x0&&x<x0+w&&y>=y0&&y<y0+h)image.setPixel(x,y,color);}
    public static void animate(String id,NativeImage image,int x0,int y0,int w,int h,double t){
        var theme=SeasonalCollection.theme(id);if(theme==null)return;
        if(!theme.newYear()){
            for(int i=0;i<30;i++){double phase=t*(.025+(i%4)*.008)+i*.61803398875;double v=phase-Math.floor(phase),u=(i*.381966+Math.sin(t*.5+i)*.035)%1;if(u<0)u++;
                int x=x0+(int)(u*w),y=y0+(int)(v*h),r=i%4==0?2:1;
                for(int k=-r;k<=r;k++){pixel(image,x+k,y,x0,y0,w,h,0xfff1fbff);pixel(image,x,y+k,x0,y0,w,h,0xfff1fbff);}if(r==2)for(int s:new int[]{-1,1}){pixel(image,x+s,y+s,x0,y0,w,h,0xffd3eaff);pixel(image,x+s,y-s,x0,y0,w,h,0xffd3eaff);}
            }
            for(int i=0;i<8;i++){double pulse=.5+.5*Math.sin(t*2.6+i*2);if(pulse>.75){int x=x0+(int)((.12+i*.618% .76)*w),y=y0+(int)((.12+i*.382% .74)*h);pixel(image,x,y,x0,y0,w,h,0xffffeb9a);}}
        }else{
            for(int burst=0;burst<4;burst++){double phase=(t*.34+burst*.27)%1;if(phase<0)phase++;double life=Math.max(0,(phase-.15)/.85),radius=life*.28;
                double cx=.2+(burst*.381966)% .6,cy=.18+(burst*.29)% .45;int color=0xff000000|Colors.mix(theme.primary(),theme.secondary(),burst/3.0);
                if(phase<.15){for(int k=0;k<5;k++)pixel(image,x0+(int)(cx*w),y0+(int)((.9-(phase/.15)*(.9-cy))*h)+k,x0,y0,w,h,color);}
                else for(int ray=0;ray<20;ray++){double a=ray*Math.PI/10+burst*.2;for(int trail=0;trail<4;trail++){double r=radius-trail*.005;int x=x0+(int)((cx+Math.cos(a)*r)*w),y=y0+(int)((cy+Math.sin(a)*r*.7+life*life*.06)*h);if(life<.94)pixel(image,x,y,x0,y0,w,h,color);}}
            }
            for(int i=0;i<20;i++){double v=(t*.06+i*.618)%1;int x=x0+(int)(((i*.381966)%1)*w),y=y0+(int)(v*h);pixel(image,x,y,x0,y0,w,h,0xff000000|theme.metal());}
        }
    }
    private SeasonalArt(){}
}
