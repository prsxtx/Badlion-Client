package org.badlion.titans.geometry;

import java.util.ArrayList;
import java.util.List;
import org.badlion.titans.cosmetics.PremiumLook;
import org.badlion.titans.cosmetics.Selection;

/** Adin CC0 PremiumAttachments geometry and transforms, shared by world and studio adapters. */
public final class PremiumAttachments {
    public record Piece(String anchor, MeshBuffer mesh, boolean fullbright) {}
    private PremiumAttachments() {}

    public static List<Piece> geometry(Selection look, PremiumLook p, double t, boolean chest,
            boolean pets, boolean running) {
        if (p == null) return List.of();
        if (!Double.isFinite(t)) throw new IllegalArgumentException("Animation time");
        var result = new ArrayList<Piece>();
        int main=0xFF000000|p.primary(),secondary=0xFF000000|p.secondary();
        var pose=new PoseStack();var body=new MeshBuffer();var glow=new MeshBuffer();
        if (p.secondPet()!=null && pets) {
            var pet=new MeshBuffer();pose.pushPose();
            pose.translate((look.leftShoulder()?1:-1)*(.4+look.styleNumber("petOffset",0)/100.0),
                    -.16-look.styleNumber("petHeight",0)/100.0,0);
            double size=look.size("companion")/100.0*(1+(p.petStage()-1)*.08);
            pose.scale(size,size,size);trick(pose,p,t);
            CompanionMesh.submit(p.secondPet(),t,pose,pet,0,secondary,
                    p.petTrick().equals("sleep")&&p.trickAge()<6000,running,p.trickAge()<6000);
            pose.popPose();result.add(new Piece("body",pet,p.material().equals("glow")));
        }
        if (!p.edition().equals("none")) {
            for(int side:new int[]{-1,1}) {
                pose.pushPose();pose.translate(side*.28,-.02,.02);
                pose.mulPose(Axis.ZP.rotation((float)(side*(.2+Math.sin(t)*.04))));
                cube(p,pose,body,-.075,-.045,-.12,.15,.075,.24,main,t);
                if(p.edition().equals("royal")) for(int i=0;i<3;i++)
                    cube(p,pose,body,-.06+i*.045,-.105,-.03,.025,.065,.04,secondary,t);
                if(p.edition().equals("eclipse")||p.edition().equals("astral")) {
                    pose.mulPose(Axis.YP.rotation((float)t));cube(p,pose,body,-.025,-.12,-.025,.05,.05,.05,secondary,t);
                }
                if(p.edition().equals("verdant")) {
                    pose.mulPose(Axis.ZP.rotation(.6f));cube(p,pose,body,-.03,-.15,0,.06,.13,.025,secondary,t);
                }
                pose.popPose();
            }
        }
        if (!p.charm().equals("none")) {
            pose.pushPose();pose.translate(.21,.5,-.16-(chest?1.5/16:0));
            pose.mulPose(Axis.ZP.rotation((float)Math.sin(t*3)*.24f));
            cube(p,pose,body,-.008,0,-.008,.016,.12,.016,secondary,t);
            pose.translate(0,.15,0);pose.mulPose(Axis.YP.rotation((float)t));
            if(p.charm().equals("comet")) for(int i=0;i<4;i++) {
                double r=.025-i*.004;cube(p,pose,glow,-r,.04+i*.04,-r,r*2,r*2,r*2,secondary,t);
            }
            if(p.charm().equals("crystal")) pose.mulPose(Axis.ZP.rotation(.785f));
            cube(p,pose,body,-.035,-.035,-.035,.07,.07,.07,main,t);
            if(p.charm().equals("star")) {
                cube(p,pose,body,-.065,-.012,-.012,.13,.024,.024,secondary,t);
                cube(p,pose,body,-.012,-.065,-.012,.024,.13,.024,secondary,t);
            }
            pose.popPose();
        }
        if(!body.faces().isEmpty()) result.add(new Piece("body",body,p.material().equals("glow")));
        if(!glow.faces().isEmpty()) result.add(new Piece("body",glow,true));
        if(look.id("shield")!=null&&!p.shieldFx().equals("none")) {
            var shield=new MeshBuffer();pose.pushPose();pose.translate(.1,.45,-.23);
            int count=p.shieldFx().equals("gears")?12:8;
            for(int i=0;i<count;i++) {
                double angle=t*(p.shieldFx().equals("flames")?2:1)+i*Math.PI*2/count;
                pose.pushPose();pose.translate(Math.cos(angle)*.16,Math.sin(angle)*.16,0);
                pose.mulPose(Axis.ZP.rotation((float)-angle));double h=p.shieldFx().equals("flames")?.08:.03;
                cube(p,pose,shield,-.015,-h/2,-.012,.03,h,.025,i%2==0?main:secondary,t);pose.popPose();
            }
            pose.popPose();result.add(new Piece("left_arm",shield,p.material().equals("glow")));
        }
        return List.copyOf(result);
    }

    public static void trick(PoseStack pose, PremiumLook p, double t) {
        if(p==null||p.trickAge()>=6000)return;
        double seconds=p.trickAge()/1000.0;
        switch(p.petTrick()) {
            case "spin" -> pose.mulPose(Axis.YP.rotation((float)(seconds*4)));
            case "bounce" -> pose.translate(0,-Math.abs(Math.sin(seconds*5))*.12,0);
            case "wave" -> pose.mulPose(Axis.ZP.rotation((float)Math.sin(seconds*9)*.2f));
            default -> {}
        }
    }
    private static void cube(PremiumLook p,PoseStack pose,MeshBuffer out,double x,double y,double z,
            double sx,double sy,double sz,int color,double t) {
        int c=p.material().equals("crystal")?0xA0000000|(color&0xFFFFFF):
                p.material().equals("metal")?0xFF000000|Colors.mix(color,0xFFFFFF,.2+.15*Math.sin(t)):color;
        out.cube(pose,MeshBuffer.WHITE,x,y,z,sx,sy,sz,c);
    }
}
