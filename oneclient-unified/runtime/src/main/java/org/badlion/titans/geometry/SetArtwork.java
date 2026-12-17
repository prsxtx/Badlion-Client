package org.badlion.titans.geometry;
// Adapted from Titans (CC0); original geometry and animation formulas.

import java.io.IOException;
import java.util.*;

/** Samples original set artwork into runtime surfaces; source PNGs are never modified. */
public final class SetArtwork {
    public static final List<String> IDS=java.util.stream.Stream.of(List.of("aurora","netherforge","starfall","sakura","royal","eclipse","verdant","astral"),AtelierCollection.IDS,SeasonalCollection.IDS).flatMap(List::stream).toList();
    private static final Map<String,NativeImage> SOURCES=new HashMap<>();
    private SetArtwork(){}
    private static NativeImage source(String id){
        if(!IDS.contains(id))throw new IllegalArgumentException("Unknown set");
        return SOURCES.computeIfAbsent(id,key->{
            try(var in=SetArtwork.class.getResourceAsStream("/assets/adin/textures/sets/"+key+".png")){
                if(in==null)throw new IOException("Missing set artwork "+key);
                return NativeImage.read(in);
            }catch(IOException e){throw new IllegalStateException(e);}
        });
    }
    public static void release(){SOURCES.values().forEach(NativeImage::close);SOURCES.clear();}
    public static void paint(String id,NativeImage target,int x0,int y0,int width,int height,double seconds){
        if(java.util.List.of("royal","eclipse","verdant","astral").contains(id)){premium(id,target,x0,y0,width,height,seconds);return;}
        var source=source(id);
        double angle=id.equals("starfall")?Math.sin(seconds*.25)*.08:0;
        double cos=Math.cos(angle),sin=Math.sin(angle);
        for(int y=0;y<height;y++)for(int x=0;x<width;x++){
            double u=(x+.5)/width,v=(y+.5)/height;
            double sx=u,sy=v;
            if(id.equals("aurora"))sx+=Math.sin(v*9+seconds*1.4)*.013;
            if(id.equals("starfall")){sx=.5+(u-.5)*cos-(v-.5)*sin;sy=.5+(u-.5)*sin+(v-.5)*cos;}
            int pixel=source.getPixel(Numbers.clamp((int)(sx*source.getWidth()),0,source.getWidth()-1),Numbers.clamp((int)(sy*source.getHeight()),0,source.getHeight()-1));
            double glow=id.equals("netherforge")?.88+.12*Math.sin(seconds*2+v*5):.96+.04*Math.sin(seconds*1.7+u*5-v*4);
            int r=(int)((pixel>>16&255)*glow),g=(int)((pixel>>8&255)*glow),b=(int)((pixel&255)*glow);
            target.setPixel(x0+x,y0+y,0xFF000000|r<<16|g<<8|b);
        }
        // Deterministic, looping motes: drifting petals, embers or shooting stars.
        for(int i=0;i<12;i++){
            double phase=seconds*(id.equals("starfall")?.12:.055)+i*.61803398875;
            double py=phase-Math.floor(phase),px=(i*.381966+Math.sin(seconds*.4+i)*.035)%1;
            if(px<0)px++;
            if(id.equals("netherforge"))py=1-py;
            int x=x0+(int)(px*(width-1)),y=y0+(int)(py*(height-1));
            int color=switch(id){case "sakura"->0xFFFFB8D4;case "netherforge"->0xFFFFC254;default->0xFFDAF9FF;};
            int length=id.equals("starfall")?6:id.equals("sakura")?3:1;
            for(int k=0;k<length;k++){
                int xx=x-k,yy=y-k/2;
                if(xx>=x0&&yy>=y0&&xx<x0+width&&yy<y0+height)target.setPixel(xx,yy,color);
            }
        }
        if(SeasonalCollection.theme(id)!=null)SeasonalArt.animate(id,target,x0,y0,width,height,seconds);
    }
    private static void premium(String id,NativeImage target,int x0,int y0,int width,int height,double t){
        int primary=switch(id){case "royal"->0xEAC45A;case "eclipse"->0xB98AFF;case "verdant"->0x6ED69D;default->0x8CC9FF;};
        for(int y=0;y<height;y++)for(int x=0;x<width;x++){
            double u=(x+.5)/width,v=(y+.5)/height,dx=u-.5,dy=v-.4,r=Math.hypot(dx,dy),angle=Math.atan2(dy,dx);
            boolean border=u<.045||u>.955||v<.025||v>.975;double light=0;
            switch(id){
                case "royal"->{boolean crown=v>.29&&v<.48&&Math.abs(dx)<.3&&(v>.4||Math.abs(Math.sin((u-.2)*Math.PI*5))<(.48-v)*7);light=crown?1:.08+.09*Math.sin(v*35+t);if(Math.abs(dx)<.02&&v>.5&&v<.85)light=.7;}
                case "eclipse"->{double crescent=Math.abs(r-.23);light=Math.max(0,1-crescent*70);if(r<.23&&Math.hypot(dx+.08,dy-.03)>.22)light=.8;light+=Math.max(0,Math.cos(angle*12+t))*Math.max(0,1-Math.abs(r-.3)*35)*.5;}
                case "verdant"->{double stem=.5+.12*Math.sin(v*8+t*.4);light=Math.abs(u-stem)<.012?.8:.04;for(int k=0;k<5;k++){double yy=.18+k*.13,xx=.5+.12*Math.sin(yy*8+t*.4)+(k%2==0?-.12:.12);double leaf=(u-xx)*(u-xx)/.012+(v-yy)*(v-yy)/.0018;if(leaf<1)light=.5+.3*(1-leaf);}}
                default->{light=.05+.15*Math.sin(r*35-t*1.5+angle*3);for(int i=0;i<16;i++){double sx=(i*.61803398875)%1,sy=(i*.381966)%1;double d=Math.hypot(u-sx,v-sy);if(d<.015)light=.65+.35*Math.sin(t+i);}}
            }
            if(border)light=.8;int color=Colors.mix(0x101624,primary,Numbers.clamp(light,0,1));target.setPixel(x0+x,y0+y,0xFF000000|color);
        }
    }

}
