package org.badlion.titans.geometry;
// Adapted from Titans (CC0); original geometry and animation formulas.
/** Original small block companions; all articulation stays in the cosmetic layer. */
public final class CompanionMesh {
    private CompanionMesh(){}
    public static void submit(String id,double t,PoseStack p,MeshBuffer c,int light){
        submit(id,t,p,c,light,-1,false,false,false);
    }
    public static void submit(String id,double t,PoseStack p,MeshBuffer c,int light,int tint,boolean sleeping,boolean running,boolean emote){
        p.pushPose();
        if(sleeping){p.translate(0,.035,0);p.scale(1,.8f,1);t=0;}
        else if(running)p.translate(0,-.10-Math.sin(t*8)*.025,.20);
        if(emote){p.translate(0,-Math.abs(Math.sin(t*5))*.09,0);p.mulPose(Axis.YP.rotation((float)Math.sin(t*3)*.3f));}
        if(id.startsWith("festive_"))SeasonalPets.submit(id,t,p,c,light,tint,sleeping);
        else if(id.startsWith("atelier_"))AtelierCompanionMesh.submit(id,t,p,c,light,tint,sleeping);
        else if(id.equals("aurora_owl")||id.equals("lava_slime")||id.equals("star_robot")||id.equals("sakura_axolotl"))SetCompanionMesh.submit(id,t,p,c,light,tint,sleeping,running);
        else legacy(id,t,p,c,light,tint);
        p.popPose();
    }
    private static void legacy(String id,double t,PoseStack p,MeshBuffer c,int light,int tint){
        p.pushPose();p.translate(0,id.equals("ghost")?-.10+Math.sin(t*2.5)*.035:Math.sin(t*2)*.006,0);
        int main=id.equals("dragon")?0xFF8E58CA:id.equals("fox")?0xFFDC863A:0xFFD8F1FC;
        main=WardrobeGeometry.multiply(main,tint);
        WardrobeGeometry.cube(p,c,-.10f,-.13f,-.08f,.20f,.14f,.18f,main,light);
        p.pushPose();p.translate(0,-.12,-.035);p.mulPose(Axis.YP.rotation((float)Math.sin(t*.8)*.18f));
        WardrobeGeometry.cube(p,c,("adin:textures/wardrobe/"+id+".png"),-.11f,-.16f,-.10f,.22f,.17f,.20f,tint,light);
        if(!id.equals("ghost")){
            WardrobeGeometry.cube(p,c,-.095f,-.22f,-.04f,.05f,.075f,.045f,main,light);
            WardrobeGeometry.cube(p,c,.045f,-.22f,-.04f,.05f,.075f,.045f,main,light);
            if(id.equals("fox"))WardrobeGeometry.cube(p,c,-.065f,-.055f,-.125f,.13f,.045f,.04f,0xFFFFEBD2,light);
        }p.popPose();
        if(id.equals("dragon"))for(int side:new int[]{-1,1}){p.pushPose();p.translate(side*.09,-.07,.035);p.mulPose(Axis.ZP.rotation((float)(side*(.3+Math.sin(t*5)*.45))));WardrobeGeometry.cube(p,c,side<0?-.15f:0,-.015f,0,.15f,.025f,.13f,0xFFB282E9,light);p.popPose();}
        if(id.equals("fox")){p.pushPose();p.translate(.06,-.055,.11);p.mulPose(Axis.ZP.rotation((float)Math.sin(t*2)*.2f));WardrobeGeometry.cube(p,c,-.04f,-.045f,0,.08f,.08f,.18f,main,light);WardrobeGeometry.cube(p,c,-.04f,-.045f,.15f,.08f,.08f,.045f,0xFFFFEBD2,light);p.popPose();}
        if(id.equals("ghost"))for(int side:new int[]{-1,1}){p.pushPose();p.translate(side*.11,-.08,0);p.mulPose(Axis.ZP.rotation((float)(side*Math.sin(t*3)*.35)));WardrobeGeometry.cube(p,c,side<0?-.06f:0,0,0,.06f,.045f,.08f,main,light);p.popPose();}
        p.popPose();
    }
}
