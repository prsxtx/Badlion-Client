package org.badlion.titans.geometry;
// Adapted from Titans (CC0); original geometry and animation formulas.

/** Original shoulder-sized pets, with separate species silhouettes and animated appendages. */
final class AtelierCompanionMesh {
    private final PoseStack p;private final MeshBuffer c;private final int light,tint,primary,secondary,metal;private final double t;private final boolean sleeping;
    private AtelierCompanionMesh(PoseStack p,MeshBuffer c,int light,int tint,double t,boolean sleep,int index){this.p=p;this.c=c;this.light=light;this.tint=tint;this.t=t;sleeping=sleep;var theme=AtelierCollection.ALL.get(index);primary=theme.primary();secondary=theme.secondary();metal=theme.metal();}
    private void box(double x,double y,double z,double w,double h,double d,int col){WardrobeGeometry.cube(p,c,(float)x,(float)y,(float)z,(float)w,(float)h,(float)d,WardrobeGeometry.multiply(0xff000000|col,tint),light);}
    private void eyes(double y,double z,double spacing){for(int side:new int[]{-1,1}){box(side*spacing-.025,y,z,.05,sleeping?.01:.045,.012,0x182032);if(!sleeping)box(side*spacing-.018,y+.004,z-.003,.012,.012,.008,0xffffff);}}
    private void limb(double x,double y,double z,double length,double width,double angle,int col){p.pushPose();p.translate(x,y,z);p.mulPose(Axis.ZP.rotation((float)angle));box(-width/2,Math.min(0,length),-width/2,width,Math.abs(length),width,col);p.popPose();}
    private void draw(int index){p.translate(0,-.02-(sleeping?0:Math.sin(t*2.2)*.012),0);
        switch(index){
            case 0->{box(-.11,-.25,-.09,.22,.19,.19,primary);box(-.085,-.27,-.065,.17,.05,.14,secondary);eyes(-.15,-.102,.065);
                for(int k=0;k<8;k++){double a=k*Math.PI/4;p.pushPose();p.translate(Math.cos(a)*.075,-.065,Math.sin(a)*.07);p.mulPose(Axis.YP.rotation((float)-a));p.mulPose(Axis.ZP.rotation((float)(.55+Math.sin(t*3+k)*.2)));box(-.025,0,-.025,.05,.10,.05,primary);p.translate(0,.08,0);p.mulPose(Axis.ZP.rotation(.65f));box(-.02,0,-.02,.04,.075,.04,secondary);p.popPose();}}
            case 1->{box(-.11,-.17,-.13,.22,.16,.25,primary);for(int k=0;k<3;k++)box(-.112,-.172,-.085+k*.075,.224,.164,.028,0x44302a);box(-.09,-.205,-.16,.18,.14,.08,primary);eyes(-.17,-.172,.055);
                for(int s:new int[]{-1,1}){p.pushPose();p.translate(s*.08,-.19,.01);p.mulPose(Axis.ZP.rotation((float)(s*(.5+Math.sin(t*18)*.35))));box(s<0?-.13:0,-.016,-.025,.13,.022,.14,secondary);p.popPose();limb(s*.055,-.23,-.10,-.07,.014,s*.45,metal);}}
            case 2->{box(-.075,-.11,-.015,.15,.10,.20,secondary);box(-.11,-.225,-.13,.22,.15,.18,0xf4ecd9);eyes(-.18,-.143,.06);box(-.055,-.105,-.18,.11,.04,.07,primary);
                for(int s:new int[]{-1,1}){limb(s*.075,-.23,-.03,-.11,.06,s*.24,primary);box(s*.07-.018,-.025,.02,.036,.045,.05,primary);}p.pushPose();p.translate(.055,-.06,.15);p.mulPose(Axis.YP.rotation((float)Math.sin(t*2)*.3f));box(-.035,-.045,0,.07,.07,.17,primary);box(-.035,-.045,.13,.07,.07,.05,0xf4ecd9);p.popPose();}
            case 3->{box(-.09,-.12,-.04,.18,.12,.20,metal);box(-.105,-.25,-.14,.21,.15,.19,primary);eyes(-.20,-.153,.06);box(-.055,-.14,-.19,.11,.05,.08,secondary);
                for(int s:new int[]{-1,1}){limb(s*.075,-.25,-.01,-.10,.025,s*.4,metal);p.pushPose();p.translate(s*.075,-.12,.04);p.mulPose(Axis.ZP.rotation((float)(s*(.4+Math.sin(t*5)*.25))));box(s<0?-.13:0,-.012,-.025,.13,.025,.12,primary);p.popPose();}limb(.015,-.06,.15,.16,.035,1.0+Math.sin(t*3)*.1,primary);}
            case 4->{box(-.11,-.20,-.075,.22,.19,.18,secondary);box(-.12,-.29,-.09,.24,.14,.19,0xf4fdff);for(int s:new int[]{-1,1}){box(s*.065-.05,-.26,-.104,.1,.075,.02,metal);limb(s*.11,-.18,0,.16,.065,s*(.2+Math.sin(t*3)*.15),primary);}eyes(-.24,-.13,.065);box(-.018,-.17,-.14,.036,.035,.035,0xf4cb7b);}
            case 5->{box(-.075,-.16,-.03,.15,.14,.16,primary);box(-.09,-.28,-.10,.18,.14,.17,primary);eyes(-.23,-.113,.052);box(-.025,-.19,-.155,.05,.035,.06,secondary);
                for(int s:new int[]{-1,1}){for(int k=0;k<3;k++)limb(s*.065,-.15,.02,.18-k*.035,.035,s*(1.0+Math.sin(t*5)*.35),k%2==0?primary:secondary);box(s*.04-.012,-.02,-.03,.025,.045,.06,metal);}for(int k=0;k<3;k++)limb((k-1)*.035,-.06,.1,.23,.025,2.25+k*.18,secondary);limb(0,-.27,0,-.08,.025,.25,secondary);}
            case 6->{box(-.09,-.13,-.065,.18,.13,.17,secondary);box(-.105,-.25,-.12,.21,.15,.18,0xf5e7ff);eyes(-.20,-.133,.06);for(int s:new int[]{-1,1}){limb(s*.06,-.25,-.025,-.17,.055,s*(.12+Math.sin(t*2)*.06),primary);box(s*.07-.025,-.02,-.05,.05,.045,.08,primary);}for(int k=0;k<5;k++)limb((k-2)*.025,-.27,-.03,-.045,.03,(k-2)*.5,secondary);box(-.035,-.055,.09,.07,.07,.07,0xf5e7ff);}
            case 7->{box(-.1,-.19,-.09,.2,.18,.22,metal);box(-.07,-.215,-.065,.14,.035,.17,primary);box(-.085,-.19,-.15,.17,.11,.08,metal);eyes(-.15,-.163,.045);
                for(int s:new int[]{-1,1})for(int k=0;k<3;k++)limb(s*.09,-.09,-.04+k*.07,.11,.019,s*(1.15+Math.sin(t*5+k)*.15),metal);
                for(int k=0;k<8;k++){double a=k*Math.PI/4;box(Math.cos(a)*.065-.018,-.24,Math.sin(a)*.065-.018,.036,.035,.036,secondary);}box(-.025,-.255,-.025,.05,.04,.05,primary);}
            case 8->{box(-.10,-.25,-.09,.20,.22,.18,primary);box(-.14,-.28,-.13,.28,.035,.26,metal);box(-.14,-.035,-.13,.28,.035,.26,metal);for(int s:new int[]{-1,1})for(int z:new int[]{-1,1})box(s*.105-.012,-.25,z*.095-.012,.025,.22,.025,metal);eyes(-.18,-.105,.05);box(-.04,-.11,-.106,.08,.03,.01,secondary);for(int s:new int[]{-1,1})limb(s*.10,-.14,0,.095,.025,s*(1+Math.sin(t*3)*.2),primary);}
            case 9->{box(-.07,-.20,-.04,.14,.18,.12,primary);box(-.08,-.31,-.10,.16,.14,.15,primary);eyes(-.27,-.113,.045);box(-.03,-.23,-.18,.06,.045,.09,secondary);
                for(int k=0;k<6;k++){double a=k*.7;box(Math.sin(a)*.065-.018,-.025+k*.012,.04+Math.cos(a)*.065,.036,.035,.036,primary);}for(int k=0;k<4;k++)limb(0,-.26+k*.045,.065,.045,.02,1.3,metal);limb(0,-.31,-.02,-.07,.023,.2,secondary);}
        }
    }
    static void submit(String id,double t,PoseStack p,MeshBuffer c,int light,int tint,boolean sleeping){int i=AtelierCollection.index(id);if(i>=0)new AtelierCompanionMesh(p,c,light,tint,t,sleeping,i).draw(i);}
}
