package org.badlion.titans.geometry;
// Adapted from Titans (CC0); original geometry and animation formulas.

/** Four original articulated pets; geometry is shared by world rendering and outfit previews. */
final class SetCompanionMesh {
    private SetCompanionMesh(){}
    private record Painter(PoseStack pose,MeshBuffer collector,int light,int tint){
        void box(float x,float y,float z,float w,float h,float d,int color){WardrobeGeometry.cube(pose,collector,x,y,z,w,h,d,WardrobeGeometry.multiply(color,tint),light);}
        void eyes(float y,float z,boolean sleeping,int color){for(int side:new int[]{-1,1}){
            box(side*.055f-.025f,y,z,.05f,sleeping?.009f:.047f,.012f,color);
            if(!sleeping)box(side*.055f-.007f,y+.012f,z-.003f,.016f,.025f,.014f,0xFF172039);
        }}
    }
    static void submit(String id,double t,PoseStack p,MeshBuffer c,int light,int tint,boolean sleeping,boolean running){
        var b=new Painter(p,c,light,tint);
        switch(id){
            case "aurora_owl"->{
                b.box(-.09f,-.18f,-.065f,.18f,.18f,.14f,0xFF6877AC);
                b.box(-.075f,-.13f,-.08f,.15f,.12f,.025f,0xFFD9E9EF);
                p.pushPose();p.translate(0,-.18,0);p.mulPose(Axis.YP.rotation((float)Math.sin(t*.7)*.25f));
                b.box(-.115f,-.12f,-.09f,.23f,.14f,.19f,0xFF9BADD1);
                b.box(-.1f,-.17f,-.025f,.04f,.07f,.05f,0xFF667BAE);b.box(.06f,-.17f,-.025f,.04f,.07f,.05f,0xFF667BAE);
                b.eyes(-.085f,-.105f,sleeping,0xFF9BF7EB);b.box(-.018f,-.025f,-.12f,.036f,.035f,.04f,0xFFFFC974);p.popPose();
                for(int side:new int[]{-1,1}){p.pushPose();p.translate(side*.085,-.16,0);p.mulPose(Axis.ZP.rotation((float)(side*(running?.7+Math.sin(t*10)*.5:.15+Math.sin(t*2)*.06))));
                    b.box(side<0?-.075f:0,0,-.025f,.075f,.16f,.09f,0xFF7ACACF);p.popPose();b.box(side*.045f-.02f,-.015f,-.095f,.04f,.035f,.07f,0xFFFFCE80);}
            }
            case "lava_slime"->{
                float bounce=sleeping?0:(float)Math.abs(Math.sin(t*3));p.translate(0,-bounce*.075,0);p.scale(1+bounce*.04f,1-bounce*.08f,1+bounce*.04f);
                b.box(-.13f,-.23f,-.11f,.26f,.23f,.23f,0xFF322632);
                b.box(-.132f,-.16f,-.112f,.264f,.026f,.234f,0xFFFF9C32);b.box(-.02f,-.232f,-.112f,.027f,.234f,.234f,0xFFFF651B);
                b.box(-.132f,-.065f,-.112f,.264f,.018f,.234f,0xFFF28B23);b.eyes(-.18f,-.127f,sleeping,0xFFFFD579);
                b.box(-.025f,-.085f,-.126f,.05f,.015f,.018f,0xFF180F1E);
            }
            case "star_robot"->{
                p.translate(0,-.025-Math.sin(t*2.5)*.025,0);
                b.box(-.08f,-.15f,-.06f,.16f,.13f,.14f,0xFFC2D1E9);b.box(-.045f,-.12f,-.068f,.09f,.055f,.018f,0xFFAA87E6);
                p.pushPose();p.translate(0,-.16,0);p.mulPose(Axis.YP.rotation((float)Math.sin(t)*.2f));
                b.box(-.12f,-.14f,-.09f,.24f,.15f,.20f,0xFFE1E9F5);b.box(-.105f,-.12f,-.098f,.21f,.105f,.02f,0xFF212D50);
                b.eyes(-.087f,-.113f,sleeping,0xFF8DEBFA);b.box(-.009f,-.21f,.005f,.018f,.075f,.02f,0xFFA6ACD8);b.box(-.025f,-.235f,-.009f,.05f,.035f,.05f,0xFFC5A0FF);p.popPose();
                for(int side:new int[]{-1,1}){p.pushPose();p.translate(side*.09,-.13,0);p.mulPose(Axis.ZP.rotation((float)(side*(.25+Math.sin(t*3)*.15))));b.box(-.025f,0,-.025f,.05f,.11f,.07f,0xFFA9B8D5);p.popPose();}
                b.box(-.055f,-.015f,-.025f,.11f,.035f,.08f,0xFF83D9EF);
            }
            case "sakura_axolotl"->{
                p.translate(0,-.025-Math.sin(t*2)*.015,0);
                b.box(-.075f,-.115f,-.01f,.15f,.105f,.20f,0xFFF3BED7);
                b.box(-.12f,-.20f,-.13f,.24f,.14f,.17f,0xFFFFD5E3);b.eyes(-.15f,-.14f,sleeping,0xFF523747);
                b.box(-.025f,-.098f,-.143f,.05f,.008f,.012f,0xFFBA7D98);
                for(int side:new int[]{-1,1})for(int i=0;i<3;i++){
                    p.pushPose();p.translate(side*.115,-.17+i*.035,-.055);p.mulPose(Axis.ZP.rotation((float)(side*(i-1)*.45+Math.sin(t*3+i)*.08)));
                    b.box(side<0?-.08f:0,-.012f,-.01f,.08f,.024f,.035f,0xFFE37EA9);p.popPose();
                }
                for(int side:new int[]{-1,1})for(float z:new float[]{.005f,.13f})b.box(side*.07f-.02f,-.025f,z,.04f,.04f,.05f,0xFFE8A2C4);
                p.pushPose();p.translate(0,-.05,.17);p.mulPose(Axis.YP.rotation((float)Math.sin(t*3)*.25f));b.box(-.018f,-.065f,0,.036f,.10f,.14f,0xFFDD8CB8);p.popPose();
                {
                    for(int row=0;row<8;row++)for(int col=0;col<16;col++){
                        Vec3 a=point(row,col),d=point(row,col+1),cc=point(row+1,col+1),bb=point(row+1,col);
                        WardrobeGeometry.quad(p,c,a,bb,cc,d,new float[]{0,0,0,1,1,1,1,0},0x2280DDEF,light,false);
                    }
                }
            }
        }
    }
    private static Vec3 point(int row,int col){double a=Math.PI*row/8,b=Math.PI*2*col/16;return new Vec3(Math.sin(a)*Math.cos(b)*.255,-.11+Math.cos(a)*.25,.015+Math.sin(a)*Math.sin(b)*.255);}
}
