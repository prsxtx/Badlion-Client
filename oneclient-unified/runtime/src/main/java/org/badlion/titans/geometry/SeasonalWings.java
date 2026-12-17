package org.badlion.titans.geometry;
// Adapted from Titans (CC0); original geometry and animation formulas.
/** Snow crystals, holly, candy feathers, golden fireworks, prisms and comet feathers. */
public final class SeasonalWings {
    private final WorldBuffer b;private final Vec3 origin,right,back;private final double flap,scale;private final int main,light,metal;
    private SeasonalWings(WorldBuffer b,Vec3 o,Vec3 r,Vec3 back,double flap,int size,SeasonalCollection.Theme theme){this.b=b;origin=o;right=r;this.back=back;this.flap=flap;scale=size/100.0;main=theme.primary();light=theme.secondary();metal=theme.metal();}
    private Vec3 p(int s,double x,double y){return origin.add(right.scale(s*x*Math.cos(flap*.7)*scale)).add(back.scale(Math.sin(flap*.7)*x*scale)).add(0,y*scale,0);}
    private void line(int s,double x,double y,double xx,double yy,int color,float w){b.cosmeticLine(p(s,x,y),p(s,xx,yy),0xff000000|color,w);}
    private void quad(int s,double x,double y,double xx,double yy,double width,int color){double dx=xx-x,dy=yy-y,length=Math.max(.0001,Math.hypot(dx,dy));double nx=-dy/length*width,ny=dx/length*width;var a=p(s,x+nx,y+ny);var bb=p(s,xx+nx*.1,yy+ny*.1);var c=p(s,xx-nx*.1,yy-ny*.1);var d=p(s,x-nx,y-ny);b.cosmeticQuad(a,bb,c,d,0xff000000|color);b.cosmeticQuad(d,c,bb,a,0xff000000|color);}
    private void star(int s,double x,double y,double r,int color){for(int i=0;i<5;i++){double a=i*Math.PI*2/5-Math.PI/2;quad(s,x,y,x+Math.cos(a)*r,y+Math.sin(a)*r,r*.17,color);}}
    private void draw(int index,double t){for(int s:new int[]{-1,1})switch(index){
        case 0->{for(int branch=0;branch<3;branch++){double angle=.7-branch*.64,dx=Math.cos(angle),dy=Math.sin(angle);quad(s,.17,.02,.17+dx*1.05,.02+dy*1.05,.023,main);for(int k=2;k<6;k++){double x=.17+dx*k*.17,y=.02+dy*k*.17;for(int side:new int[]{-1,1})quad(s,x,y,x+Math.cos(angle+side*.9)*.18,y+Math.sin(angle+side*.9)*.18,.016,light);}}for(int k=0;k<5;k++)star(s,.35+k*.19,.6-((t*.12+k*.17)%1)*1.3,.03,light);}
        case 1->{for(int k=0;k<7;k++){double x=.16+k*.14,y=.08+Math.sin(k*.32)*.45;quad(s,.15,.02,x,y,.018,metal);quad(s,x,y,x+.28,y-.48-k*.025,.12,k%2==0?0x248447:0x70b676);line(s,x,y,x+.28,y-.48-k*.025,metal,1);if(k%2==0)star(s,x+.05,y-.07,.04,main);}for(int k=0;k<3;k++)quad(s,.2,.02,.7+k*.15,-.7-k*.12,.04,main);}
        case 2->{for(int k=0;k<9;k++){double x=.18+k*.12,y=.10+Math.sin(k*.2)*.45;for(int stripe=0;stripe<6;stripe++){double a=stripe/6.0,d=(stripe+1)/6.0;quad(s,x+a*.25,y-a*(.55+k*.025),x+d*.25,y-d*(.55+k*.025),.055,(stripe+k)%2==0?0xe45764:light);}star(s,x+.04,y,.04,metal);}}
        case 3->{double phase=(t*.30)%1;for(int k=0;k<18;k++){double a=.85-k*.11;double length=.72+.42*Math.sin(k*.33+phase*2);quad(s,.20,.02,.20+Math.cos(a)*length,.02+Math.sin(a)*length,.023,Colors.mix(main,light,k/18.0));star(s,.20+Math.cos(a)*length,.02+Math.sin(a)*length,.035,light);}star(s,.55,.2,.14,main);}
        case 4->{for(int k=0;k<7;k++){double x=.18+k*.14,y=.13+Math.sin(k*.3)*.42;int color=java.awt.Color.HSBtoRGB((float)((k*.10+t*.025)%1),.45f,1)&0xffffff;quad(s,x,y,x+.25,y-.70-k*.03,.12,color);line(s,x,y,x+.25,y-.70-k*.03,light,1);}star(s,.25,.28,.13,light);}
        case 5->{for(int k=0;k<9;k++){double x=.18+k*.12,y=.1+Math.sin(k*.23)*.44;quad(s,x,y,x+.16,y-.58-k*.04,.07,Colors.mix(main,light,k/9.0));}for(int k=0;k<6;k++){double phase=(t*.18+k*.15)%1;star(s,.3+phase*.9,.65-phase*1.5,.035,light);}star(s,.5,.2,.16,metal);}
    }}
    public static boolean render(WorldBuffer b,String id,Vec3 o,Vec3 r,Vec3 back,double t,double flap,int size){
        if(!id.startsWith("festive_"))return false;var theme=SeasonalCollection.asset(id);if(theme==null)return false;
        new SeasonalWings(b,o,r,back,flap,size,theme).draw(SeasonalCollection.IDS.indexOf(theme.id()),t);return true;
    }
}
