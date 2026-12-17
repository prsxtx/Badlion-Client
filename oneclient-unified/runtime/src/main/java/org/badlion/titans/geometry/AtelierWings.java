package org.badlion.titans.geometry;
// Adapted from Titans (CC0); original geometry and animation formulas.

/** Ten original articulated silhouettes, shared by the world and the native wardrobe preview. */
public final class AtelierWings {
    private final WorldBuffer b;private final Vec3 origin,right,back;private final double t,flap,scale;private final int primary,secondary,metal;
    private AtelierWings(WorldBuffer b,Vec3 o,Vec3 r,Vec3 back,double t,double flap,int size,AtelierCollection.Theme theme){this.b=b;origin=o;right=r;this.back=back;this.t=t;this.flap=flap;scale=size/100.0;primary=theme.primary();secondary=theme.secondary();metal=theme.metal();}
    private Vec3 point(int side,double x,double y,double z){return origin.add(right.scale(side*x*Math.cos(flap*.7)*scale)).add(back.scale((z+Math.sin(flap*.7)*x)*scale)).add(0,y*scale,0);}
    private void face(int s,double[][] p,int color){var a=point(s,p[0][0],p[0][1],0);var bb=point(s,p[1][0],p[1][1],0);var c=point(s,p[2][0],p[2][1],0);var d=p.length>3?point(s,p[3][0],p[3][1],0):c;b.cosmeticQuad(a,bb,c,d,0xff000000|color);b.cosmeticQuad(d,c,bb,a,0xff000000|color);}
    private void line(int s,double x,double y,double xx,double yy,int color,double width){b.cosmeticLine(point(s,x,y,-.006),point(s,xx,yy,-.006),0xff000000|color,(float)width);}
    private void petal(int s,double x,double y,double length,double width,double angle,int color){
        double ux=Math.cos(angle),uy=Math.sin(angle),px=-uy,py=ux;
        for(int i=0;i<12;i++){double f=i/12.0,g=(i+1)/12.0,w=Math.sin(f*Math.PI)*width,v=Math.sin(g*Math.PI)*width;
            face(s,new double[][]{{x+ux*f*length+px*w,y+uy*f*length+py*w},{x+ux*g*length+px*v,y+uy*g*length+py*v},{x+ux*g*length-px*v,y+uy*g*length-py*v},{x+ux*f*length-px*w,y+uy*f*length-py*w}},Colors.mix(color,secondary,f*.4));
        }
        line(s,x,y,x+ux*length,y+uy*length,metal,1);
    }
    private void ribbon(int s,int strand,double length,int color){double px=.16,py=.12-strand*.11;
        for(int k=1;k<=20;k++){double f=k/20.0,x=.16+length*f,y=.16-strand*.11-.9*f*f+Math.sin(f*5+t*1.3+strand)*f*.15,w=(1-f)*.07+.012;face(s,new double[][]{{px,py-w},{x,y-w},{x,y+w},{px,py+w}},Colors.mix(color,secondary,f*.65));px=x;py=y;}
    }
    private void draw(int index){for(int s:new int[]{-1,1})switch(index){
        case 0->{for(int i=0;i<7;i++)ribbon(s,i,1.3-i*.09,primary);for(int i=0;i<9;i++){double x=.26+i*.12,y=.02-.38*x*x;petal(s,x,y,.055,.025,0,secondary);}}
        case 1->{for(int row=0;row<3;row++)for(int col=0;col<4-row;col++){double x=.30+col*.29+row*.14,y=.52-row*.26,r=.16;for(int k=0;k<6;k++){double a=k*Math.PI/3,d=(k+1)*Math.PI/3;face(s,new double[][]{{x,y},{x+Math.cos(a)*r,y+Math.sin(a)*r},{x+Math.cos(d)*r,y+Math.sin(d)*r}},Colors.mix(primary,secondary,.3+row*.15));line(s,x+Math.cos(a)*r,y+Math.sin(a)*r,x+Math.cos(d)*r,y+Math.sin(d)*r,metal,1.8);}}}
        case 2->{face(s,new double[][]{{.14,.14},{.85,.87},{1.55,.20},{.40,-.50}},secondary);face(s,new double[][]{{.14,.14},{.85,.87},{.70,.05}},primary);face(s,new double[][]{{.70,.05},{1.55,.20},{.40,-.50}},metal);line(s,.14,.14,1.55,.20,primary,2);line(s,.85,.87,.70,.05,primary,1.5);}
        case 3->{for(int k=0;k<4;k++){double x=.40+k*.31;face(s,new double[][]{{.15,.12},{x,.75-k*.14},{x+.30,.40-k*.21},{x+.15,-.14-k*.23}},Colors.mix(0x163d68,primary,.25+k*.12));line(s,.15,.12,x,.75-k*.14,metal,2);line(s,x,.75-k*.14,x+.30,.40-k*.21,secondary,2);}for(int k=0;k<5;k++)line(s,.4+k*.2,.2-k*.13,.58+k*.2,.38-k*.13,secondary,2.5);}
        case 4->{for(int k=0;k<11;k++){double x=.18+k*.105,y=.18+Math.sin(k*.16)*.4;face(s,new double[][]{{x-.035,y},{x+.07,y+.09},{x+.18,y-.45-k*.04},{x+.03,y-.56-k*.04}},Colors.mix(primary,secondary,k/11.0));line(s,x+.04,y,x+.1,y-.4-k*.04,0xffffff,1);}}
        case 5->{for(int k=0;k<9;k++){double angle=.42-k*.14+Math.sin(t*2+k)*.045;petal(s,.18+k*.10,.08+k*.035,1.2-k*.04,.10,angle-.60,Colors.mix(primary,0xffcf52,k/10.0));}for(int k=0;k<3;k++)ribbon(s,k+3,1.1,0xffb74a);}
        case 6->{for(int k=0;k<5;k++)petal(s,.16,.04,.95+k*.09,.18,.72-k*.39,Colors.mix(primary,secondary,k/5.0));for(int k=0;k<7;k++)petal(s,.45+k*.11,-.25-k*.09,.035,.02,0,metal);}
        case 7->{for(int k=0;k<9;k++){double f=k/8.0,x=.22+f*1.18,y=.14+Math.sin(f*2.4)*.55;face(s,new double[][]{{x-.045,y},{x+.045,y},{x+.06,y-.55},{x-.03,y-.65}},k%2==0?metal:primary);line(s,.15,.10,x,y,metal,2);}for(int k=0;k<16;k++){double a=k*Math.PI/8,d=(k+1)*Math.PI/8;line(s,.52+Math.cos(a)*.26,.15+Math.sin(a)*.26,.52+Math.cos(d)*.26,.15+Math.sin(d)*.26,secondary,2);}}
        case 8->{for(int k=0;k<8;k++){double x=.2+k*.115,y=.45-k*.11;petal(s,x,y,.9-k*.045,.10,-.6+Math.sin(t+k)*.1,Colors.mix(primary,secondary,k/8.0));}for(int k=0;k<5;k++){double x=.45+k*.14,y=.55+Math.sin(t*1.2+k)*.08;petal(s,x,y,.035,.025,0,secondary);}}
        case 9->{for(int branch=0;branch<5;branch++){double x=.25+branch*.23,y=.10+Math.sin(branch)*.16;line(s,.12,-.25,x,y,metal,4);for(int k=0;k<3;k++){double xx=x+.12*k,yy=y+.19*k;line(s,x,y,xx,yy,primary,4);petal(s,xx,yy,.14,.06,.3+k*.6,k%2==0?primary:secondary);}}}
    }}
    public static boolean render(WorldBuffer b,String id,Vec3 o,Vec3 r,Vec3 back,double t,double flap,int size){
        if(!id.startsWith("atelier_"))return false;int index=AtelierCollection.index(id);if(index<0)return false;
        new AtelierWings(b,o,r,back,t,flap,size,AtelierCollection.ALL.get(index)).draw(index);return true;
    }
}
