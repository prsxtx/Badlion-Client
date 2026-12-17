package org.badlion.titans.geometry;

import org.badlion.titans.cosmetics.CosmeticCatalog;
import org.badlion.titans.cosmetics.Selection;

/** Entry point for mapping-independent, original Titans articulated geometry. */
public final class AppearanceGeometry {
    private AppearanceGeometry(){}
    public static MeshBuffer shield(String id,boolean left){
        return shield(id,left,Selection.DEFAULT_SHIELD_SIZE);
    }
    public static MeshBuffer shield(String id,boolean left,int size){
        return shield(id,left,size,0);
    }
    public static MeshBuffer shield(String id,boolean left,int size,int detail){
        if(size<75||size>150)throw new IllegalArgumentException("Shield size");
        String model=CapeFrames.shieldModel(id);if(model==null)return new MeshBuffer();
        MeshBuffer source=ShieldMesh.get(model,detail).geometry(MeshBuffer.WHITE),output=new MeshBuffer();
        var pose=new PoseStack();pose.mulPose(Axis.XP.rotation((float)-Math.PI/2));pose.mulPose(Axis.YP.rotation((float)Math.PI));
        pose.translate((left?-1:1)/16.0,2/16.0,-10/16.0);
        // Original shield item third-person transform, including the mirrored offhand transform.
        pose.translate((left?-10:10)/16.0,6/16.0,(left?12:-4)/16.0);pose.mulPose(Axis.YP.rotation((float)(left?-Math.PI/2:Math.PI/2)));
        // ItemTransform centers the model, then shield.json reverses Y/Z before Adin's special renderer.
        pose.translate(-.5,-.5,-.5);
        pose.scale(1,-1,-1);
        pose.scale(size/100.0,size/100.0,size/100.0);
        for(var face:source.faces())output.quad(pose,MeshBuffer.WHITE,face.a().position(),face.b().position(),face.c().position(),face.d().position(),new float[]{face.a().u(),face.a().v(),face.b().u(),face.b().v(),face.c().u(),face.c().v(),face.d().u(),face.d().v()},-1);
        return output;
    }
    public static MeshBuffer heldShield(String model,int size){
        if(size<75||size>150)throw new IllegalArgumentException("Shield size");
        var pose=new PoseStack();pose.scale(size/100.0,size/100.0,size/100.0);
        var output=new MeshBuffer();
        for(var face:ShieldMesh.get(model).geometry(MeshBuffer.WHITE).faces()) {
            output.quad(pose,MeshBuffer.WHITE,face.a().position(),face.b().position(),face.c().position(),face.d().position(),
                    new float[]{face.a().u(),face.a().v(),face.b().u(),face.b().v(),face.c().u(),face.c().v(),face.d().u(),face.d().v()},-1);
        }
        return output;
    }
    public static MeshBuffer wings(String id,double seconds){
        if(id==null||!CosmeticCatalog.contains("wings",id))return new MeshBuffer();
        if(!Double.isFinite(seconds))throw new IllegalArgumentException("Animation time");
        var world=new WorldBuffer();WingsRenderer.geometry(world,id,Vec3.ZERO,new Vec3(1,0,0),new Vec3(0,0,1),seconds,.3+Math.sin(seconds*3)*.22,100);
        var output=new MeshBuffer();var pose=new PoseStack();
        for(var quad:world.textured())output.face(quad.texture(),flip(quad.a()),flip(quad.b()),flip(quad.c()),flip(quad.d()),quad.color());
        var quads=world.quads();for(int i=0;i<quads.size();i+=2){var q=quads.get(i);output.quad(pose,MeshBuffer.WHITE,flip(q.a()),flip(q.b()),flip(q.c()),flip(q.d()),new float[]{0,0,1,0,1,1,0,1},q.color());}
        for(var line:world.lines()){
            Vec3 axis=line.to().subtract(line.from()),side=new Vec3(-axis.y,axis.x,0).normalize().scale(.004*line.width());
            output.quad(pose,MeshBuffer.WHITE,flip(line.from().add(side)),flip(line.to().add(side)),flip(line.to().subtract(side)),flip(line.from().subtract(side)),new float[]{0,0,1,0,1,1,0,1},line.color());
        }
        return output;
    }
    private static Vec3 flip(Vec3 value){return new Vec3(value.x,-value.y,value.z);}
    private static MeshBuffer.Vertex flip(WorldBuffer.TextureVertex value){return new MeshBuffer.Vertex(flip(value.position()),value.u(),value.v());}
    public static MeshBuffer pet(String id,double seconds,int tint,boolean sleeping,boolean running,boolean emote){
        return pet(id,seconds,tint,sleeping,running,emote,null);
    }
    public static MeshBuffer pet(String id,double seconds,int tint,boolean sleeping,boolean running,boolean emote,org.badlion.titans.cosmetics.PremiumLook premium){
        if(id==null||!CosmeticCatalog.contains("companion",id))return new MeshBuffer();
        if(!Double.isFinite(seconds))throw new IllegalArgumentException("Animation time");
        var pose=new PoseStack();var buffer=new MeshBuffer();
        if(premium!=null){double evolution=1+(premium.petStage()-1)*.08;pose.scale(evolution,evolution,evolution);PremiumAttachments.trick(pose,premium,seconds);}
        CompanionMesh.submit(id,seconds,pose,buffer,0,tint,sleeping,running,emote);
        return buffer;
    }
}
