package org.badlion.titans.geometry;

import com.google.gson.*;
import org.badlion.titans.cosmetics.*;
import java.util.*;

/** Titans CC0 item-part selection and canonical grip/display layout, independent of game mappings. */
public final class ItemGeometry {
    public record Part(String name,String model){}
    private record Key(String id,boolean display){}
    private static final Map<Key,Layout> LAYOUTS=new LinkedHashMap<>(32,.75f,true){@Override protected boolean removeEldestEntry(Map.Entry<Key,Layout> e){return size()>128;}};
    private record Layout(PoseStack local,double fit,Vec3 center) {
        Vec3 transform(ObjMesh.Vertex vertex){Vec3 point=local.transform(new Vec3(vertex.x(),vertex.y(),vertex.z()));return point.subtract(center).scale(fit).add(new Vec3(.5,.5,.5));}
    }
    private ItemGeometry(){}
    public static List<Part> parts(CosmeticCatalog.Entry item,int pull,int frame){
        if(!Set.of("sword","bow").contains(item.data().get("kind").getAsString())||pull<0||pull>3||frame<0||frame>3)throw new IllegalArgumentException("Invalid cosmetic item state");
        List<Part> selected=new ArrayList<>();
        for(JsonElement raw:item.data().getAsJsonArray("parts")){
            JsonObject value=raw.getAsJsonObject();String name=value.get("name").getAsString();
            boolean include=item.data().get("kind").getAsString().equals("sword")?name.equals("model")||name.equals("blade_"+frame):
                name.equals("bow")||name.equals("bow_"+(frame%3))||name.equals("string_"+pull)||pull>0&&(name.equals("arrow")||name.equals("arrow_"+(frame%3)));
            if(include)selected.add(new Part(name,value.get("model").getAsString()));
        }
        return List.copyOf(selected);
    }
    public static int frames(CosmeticCatalog.Entry item){
        boolean bow=false;for(JsonElement raw:item.data().getAsJsonArray("parts")){
            String name=raw.getAsJsonObject().get("name").getAsString();if(name.startsWith("blade_"))return 4;if(name.startsWith("bow_"))bow=true;
        }return bow?3:1;
    }
    public static MeshBuffer mesh(String kind,String id,String material,int pull,int frame,int color,boolean display){
        return mesh(kind,id,material,pull,frame,color,display,100);
    }
    public static MeshBuffer mesh(String kind,String id,String material,int pull,int frame,int color,boolean display,int sizePercent){
        CosmeticCatalog.Entry item=CosmeticCatalog.get(kind,id);if(item==null)throw new IllegalArgumentException("Unknown item cosmetic");
        Layout layout; synchronized(LAYOUTS){layout=LAYOUTS.computeIfAbsent(new Key(id,display),key->layout(item,display));}
        JsonObject textures=item.data().getAsJsonObject("textures");MeshBuffer result=new MeshBuffer();
        Vec3 grip = display || kind.equals("bow") ? new Vec3(.5,.5,.5) : new Vec3(.25,.25,.5);
        double scale = Math.max(75,Math.min(150,sizePercent)) / 100.0;
        for(Part part:parts(item,pull,frame)){
            String key=kind.equals("bow")?(part.name().startsWith("bow_")||part.name().startsWith("arrow_")?"bow_"+(frame%3):"bow"):material+"_"+frame;
            JsonElement texture=textures.get(key);if(texture==null&&kind.equals("sword"))texture=textures.get(material);
            if(texture==null)continue;String image=texture.getAsString();
            List<ObjMesh.Vertex> vertices=ObjMesh.get(part.model()).vertices();int tint=0xff000000|(item.tintable()?color&0xffffff:0xffffff);
            for(int i=0;i<vertices.size();i+=4){
                var a=vertices.get(i);var b=vertices.get(i+1);var c=vertices.get(i+2);var d=vertices.get(i+3);
                result.face(image,vertex(layout,a,grip,scale),vertex(layout,b,grip,scale),vertex(layout,c,grip,scale),vertex(layout,d,grip,scale),tint);
            }
        }
        return result;
    }
    private static MeshBuffer.Vertex vertex(Layout layout,ObjMesh.Vertex vertex,Vec3 grip,double scale){
        return new MeshBuffer.Vertex(layout.transform(vertex).subtract(grip).scale(scale).add(grip),vertex.u(),vertex.v());
    }
    private static Layout layout(CosmeticCatalog.Entry item,boolean display){
        String kind=item.data().get("kind").getAsString();boolean bow=kind.equals("bow"),fire=item.id().startsWith("fire_sword");
        List<Part> all=new ArrayList<>();for(JsonElement raw:item.data().getAsJsonArray("parts")){JsonObject part=raw.getAsJsonObject();all.add(new Part(part.get("name").getAsString(),part.get("model").getAsString()));}
        Part base=all.stream().filter(p->p.name().equals(bow?"bow":"model")).findFirst().orElse(all.get(0));
        double min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY,gripMin=Double.POSITIVE_INFINITY,gripMax=Double.NEGATIVE_INFINITY;
        for(var v:ObjMesh.get(base.model()).vertices()){gripMin=Math.min(gripMin,v.y());gripMax=Math.max(gripMax,v.y());}
        for(Part part:fire?all:List.of(base))for(var v:ObjMesh.get(part.model()).vertices()){min=Math.min(min,v.y());max=Math.max(max,v.y());}
        double grip=bow||item.id().startsWith("atelier_")?0:fire?(gripMin+gripMax)*.5:gripMin+(gripMax-gripMin)*.12;
        double size=(bow?.90:fire?1.2:1)/Math.max(.01,max-min);
        PoseStack local=new PoseStack();local.translate(bow?.5:.25,bow?.5:.25,.5);local.mulPose(Axis.ZP.rotation(-(float)Math.PI/4));local.scale(size,size,size);local.mulPose(Axis.YP.rotation((float)Math.PI/2));local.translate(0,-grip,0);
        if(!display)return new Layout(local,1,new Vec3(.5,.5,.5));
        double[] lo={Double.POSITIVE_INFINITY,Double.POSITIVE_INFINITY,Double.POSITIVE_INFINITY},hi={Double.NEGATIVE_INFINITY,Double.NEGATIVE_INFINITY,Double.NEGATIVE_INFINITY};
        for(Part part:all)for(var v:ObjMesh.get(part.model()).vertices()){
            Vec3 p=local.transform(new Vec3(v.x(),v.y(),v.z()));double[] values={p.x,p.y,p.z};for(int axis=0;axis<3;axis++){lo[axis]=Math.min(lo[axis],values[axis]);hi[axis]=Math.max(hi[axis],values[axis]);}
        }
        return new Layout(local,.86/Math.max(.01,Math.max(hi[0]-lo[0],Math.max(hi[1]-lo[1],hi[2]-lo[2]))),new Vec3((lo[0]+hi[0])*.5,(lo[1]+hi[1])*.5,(lo[2]+hi[2])*.5));
    }
}
