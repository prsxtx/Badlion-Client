package org.badlion.titans.geometry;
// Adapted from Titans (CC0); original geometry and animation formulas.

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Wavefront geometry retains the original atlas coordinates and is centered on Minecraft's shield grip. */
public final class ShieldMesh {
    public static final Set<String> MODELS=java.util.stream.Stream.concat(Set.of("classic","round","heart","ice","flame","anime","dragon","vanguard","vanguard_original","vanguard_alt","bowtie","titans_aegis").stream(),java.util.stream.Stream.concat(AtelierCollection.IDS.stream().map(id->"atelier_"+id),SeasonalCollection.IDS.stream().map(id->"festive_"+id))).collect(java.util.stream.Collectors.toUnmodifiableSet());
    private static final Map<String,ShieldMesh> CACHE=new HashMap<>();
    private static final int[] QUAD_TRIANGLE={0,1,2,2};
    private record Vertex(float x,float y,float z,float u,float v,float nx,float ny,float nz){}
    private final List<Vertex> vertices;
    private ShieldMesh(List<Vertex> vertices){if(vertices.isEmpty()||vertices.size()>75000)throw new IllegalStateException("Shield model budget");this.vertices=List.copyOf(vertices);}
    public static synchronized ShieldMesh get(String model){return get(model,0);}
    public static synchronized ShieldMesh get(String model,int detail){
        int level=Math.max(0,Math.min(2,detail));
        if(model.equals("titans_aegis")||model.startsWith("atelier_")||model.startsWith("festive_")||Set.of("bowtie","flame","vanguard").contains(model)||ShieldMesh.class.getResource(resource(model,level))==null)level=0;
        final int selected=level;
        return CACHE.computeIfAbsent(model+"#"+selected,ignored->load(model,selected));
    }
    public int triangles(){return vertices.size()/3;}
    public MeshBuffer geometry(String texture){
        var output=new MeshBuffer();
        for(int i=0;i<vertices.size();i+=3){var a=vertex(vertices.get(i));var b=vertex(vertices.get(i+1));var c=vertex(vertices.get(i+2));output.face(texture,a,b,c,c,-1);}
        return output;
    }
    private static MeshBuffer.Vertex vertex(Vertex value){return new MeshBuffer.Vertex(new Vec3(value.x,value.y,value.z),value.u,value.v);}
    private static String resource(String model,int level){
        String file=switch(model){case "anime"->"flame";case "vanguard_original"->"vanguard";default->model;};
        return "/assets/adin/models/"+(level==0?"":"lod/"+level+"/")+"cosmetic/shield/"+file+".obj";
    }
    private static ShieldMesh load(String model,int level){
        if(!MODELS.contains(model))throw new IllegalArgumentException("Unknown shield model "+model);
        if(model.equals("titans_aegis"))return aegis();
        if(model.startsWith("atelier_"))return atelier(model.substring(8));
        if(model.startsWith("festive_"))return atelier(switch(model.substring(8)){case "winter_snowglobe"->"frostwarden";case "winter_nutcracker"->"stormcaller";case "winter_gingerbread"->"honeycourt";case "newyear_midnight"->"clockwork";case "newyear_prism"->"paperdream";default->"moonlotus";});
        if(model.equals("bowtie"))return panel(.78f,.3184f);
        if(model.equals("flame"))return panel(.6875f,.6875f);
        if(model.equals("vanguard"))return panel(.6875f,.6875f,.5f,.5f);
        List<Vector3f> positions=new ArrayList<>(),normals=new ArrayList<>();List<float[]> uv=new ArrayList<>();List<int[][]> faces=new ArrayList<>();
        String resource=resource(model,level);
        try(var stream=ShieldMesh.class.getResourceAsStream(resource)){
            if(stream==null)throw new IOException("Missing shield model "+model);
            try(var reader=new BufferedReader(new InputStreamReader(stream,StandardCharsets.UTF_8))){
                String line;while((line=reader.readLine())!=null){
                    String[] p=line.trim().split("\\s+");if(p.length<2)continue;
                    switch(p[0]){
                        case "v" -> positions.add(vector(p));
                        case "vn" -> normals.add(vector(p));
                        case "vt" -> uv.add(new float[]{Float.parseFloat(p[1]),Float.parseFloat(p[2])});
                        case "f" -> {int[][] face=new int[p.length-1][];for(int i=1;i<p.length;i++){String[] v=p[i].split("/",-1);face[i-1]=new int[]{index(v[0],positions.size()),v.length>1&&!v[1].isEmpty()?index(v[1],uv.size()):-1,v.length>2&&!v[2].isEmpty()?index(v[2],normals.size()):-1};}faces.add(face);}
                    }
                }
            }
        }catch(IOException|RuntimeException e){throw new IllegalStateException("Cannot load shield model "+model,e);}
        if(positions.isEmpty()||faces.isEmpty())throw new IllegalStateException("Empty shield mesh");
        Vector3f min=new Vector3f(Float.POSITIVE_INFINITY),max=new Vector3f(Float.NEGATIVE_INFINITY);
        positions.forEach(p -> {min.min(p);max.max(p);});Vector3f center=new Vector3f(min).add(max).mul(.5f);
        float scale=1.375f/(max.y-min.y);
        // Most supplied models face +Z; Minecraft's shield front faces -Z. Round already faces -Z.
        float facing=model.equals("round")?1f:-1f;
        List<Vertex> output=new ArrayList<>();
        for(var face:faces)for(int i=1;i+1<face.length;i++){
            // Preserve the artwork's horizontal direction after Minecraft's shield transform.
            int[][] corners={face[0],face[i],face[i+1]};Vector3f[] pts=new Vector3f[3];
            for(int c=0;c<3;c++){
                pts[c]=new Vector3f(positions.get(corners[c][0])).sub(center).mul(scale).mul(-facing,-1,facing);
                if(model.equals("ice")){float x=pts[c].x;pts[c].x=-pts[c].y;pts[c].y=x;}
                pts[c].z-=.09375f;
            }
            Vector3f normal=new Vector3f(pts[1]).sub(pts[0]).cross(new Vector3f(pts[2]).sub(pts[0]));
            if(normal.lengthSquared()<1e-12)continue;normal.normalize();
            for(int c=0;c<3;c++){
                var point=pts[c];var t=corners[c][1]<0?new float[]{0,0}:uv.get(corners[c][1]);float u=t[0],v=t[1];
                if(model.startsWith("vanguard")){u=repairUv(u);v=repairUv(v);}
                Vector3f n=corners[c][2]<0?new Vector3f(normal):new Vector3f(normals.get(corners[c][2])).mul(-facing,-1,facing);
                if(corners[c][2]>=0&&model.equals("ice")){float x=n.x;n.x=-n.y;n.y=x;}
                if(n.lengthSquared()<1e-8)n.set(normal);else n.normalize();
                if(!point.isFinite()||!n.isFinite()||!Float.isFinite(u)||!Float.isFinite(v))throw new IllegalStateException("Non-finite shield vertex");
                // These supplied OBJ exports already use the PNG's top-left texture origin.
                output.add(new Vertex(point.x,point.y,point.z,Numbers.clamp(u,0,1),Numbers.clamp(v,0,1),n.x,n.y,n.z));
            }
        }
        return new ShieldMesh(output);
    }
    private static Vector3f vector(String[] p){return new Vector3f(Float.parseFloat(p[1]),Float.parseFloat(p[2]),Float.parseFloat(p[3]));}
    private static int index(String value,int size){int n=Integer.parseInt(value);int i=n<0?size+n:n-1;if(i<0||i>=size)throw new IllegalArgumentException("Invalid OBJ index");return i;}
    private static float repairUv(float value){return Math.abs(value)>1?value/256f:Math.abs(value)<.0041f?value*256f:value;}
    private static ShieldMesh aegis(){
        float[][] outline={{-.48f,-.58f},{-.34f,-.6875f},{.34f,-.6875f},{.48f,-.58f},{.48f,.26f},{.25f,.53f},{0,.6875f},{-.25f,.53f},{-.48f,.26f}};
        return outlined(outline);
    }
    private static ShieldMesh atelier(String id){
        if(id.equals("clockwork")){float[][] outline=new float[48][2];for(int i=0;i<48;i++){double a=i*Math.PI/24;float r=(i%4==0||i%4==3)?1:.92f;outline[i]=new float[]{(float)Math.cos(a)*.48f*r,(float)Math.sin(a)*.66f*r};}return outlined(outline);}
        float[][] outline=switch(id){
            case "abyssal"->new float[][]{{0,-.68f},{.31f,-.59f},{.48f,-.34f},{.40f,.10f},{.48f,.36f},{.25f,.53f},{0,.68f},{-.25f,.53f},{-.48f,.36f},{-.40f,.1f},{-.48f,-.34f},{-.31f,-.59f}};
            case "honeycourt"->new float[][]{{0,-.68f},{.46f,-.34f},{.46f,.34f},{0,.68f},{-.46f,.34f},{-.46f,-.34f}};
            case "paperdream"->new float[][]{{0,-.68f},{.48f,-.10f},{.31f,.37f},{0,.68f},{-.31f,.37f},{-.48f,-.10f}};
            case "stormcaller"->new float[][]{{0,-.68f},{.32f,-.5f},{.48f,-.19f},{.34f,.02f},{.48f,.20f},{.21f,.39f},{0,.68f},{-.21f,.39f},{-.48f,.20f},{-.34f,.02f},{-.48f,-.19f},{-.32f,-.5f}};
            case "frostwarden"->new float[][]{{-.23f,-.67f},{.23f,-.67f},{.48f,-.25f},{.36f,.40f},{0,.68f},{-.36f,.40f},{-.48f,-.25f}};
            case "emberphoenix"->new float[][]{{0,-.68f},{.16f,-.41f},{.34f,-.59f},{.40f,-.17f},{.48f,-.33f},{.43f,.27f},{.21f,.52f},{0,.68f},{-.21f,.52f},{-.43f,.27f},{-.48f,-.33f},{-.40f,-.17f},{-.34f,-.59f},{-.16f,-.41f}};
            case "moonlotus"->new float[][]{{0,-.68f},{.16f,-.43f},{.33f,-.58f},{.39f,-.24f},{.48f,-.31f},{.42f,.27f},{.23f,.53f},{0,.68f},{-.23f,.53f},{-.42f,.27f},{-.48f,-.31f},{-.39f,-.24f},{-.33f,-.58f},{-.16f,-.43f}};
            case "ghostlight"->new float[][]{{0,-.68f},{.33f,-.46f},{.42f,-.26f},{.42f,.48f},{.22f,.65f},{-.22f,.65f},{-.42f,.48f},{-.42f,-.26f},{-.33f,-.46f}};
            default->new float[][]{{0,-.67f},{.15f,-.52f},{.32f,-.57f},{.46f,-.25f},{.48f,.10f},{.34f,.40f},{0,.68f},{-.34f,.40f},{-.48f,.10f},{-.46f,-.25f},{-.32f,-.57f},{-.15f,-.52f}};
        };return outlined(outline);
    }
    private static ShieldMesh outlined(float[][] outline){
        List<Vertex> vertices=new ArrayList<>();
        for(int side:new int[]{-1,1})for(int i=0;i<outline.length;i++){
            float[] a=outline[i],b=outline[(i+1)%outline.length];
            float[][] triangle=side<0?new float[][]{{0,0},b,a}:new float[][]{{0,0},a,b};
            for(float[] p:triangle)vertices.add(new Vertex(p[0],p[1],-.09375f+side*.035f,.5f+p[0],.5f+p[1]/1.375f,0,0,side));
            if(side==1){float[][] edge={{a[0],a[1],-.12875f},{b[0],b[1],-.12875f},{b[0],b[1],-.05875f},{a[0],a[1],-.05875f}};
                for(int j:new int[]{0,1,2,0,2,3}){var p=edge[j];vertices.add(new Vertex(p[0],p[1],p[2],.02f,.02f,a[0],a[1],0));}}
        }
        return new ShieldMesh(vertices);
    }
    private static ShieldMesh panel(float w,float h){
        return panel(w,h,1,1);
    }
    private static ShieldMesh panel(float w,float h,float atlasW,float atlasH){
        List<Vertex> vertices=new ArrayList<>();
        for(int side:new int[]{-1,1}){
            float z=-.09375f+side*.025f;float[][] p={{-w,-h,0,0},{-w,h,0,1},{w,h,1,1},{w,-h,1,0}};
            for(int i:side<0?new int[]{0,1,2,0,2,3}:new int[]{0,2,1,0,3,2}){
                var v=p[i];float u=(side<0?v[2]:1-v[2])*atlasW;
                float texV=v[3]*atlasH+(side>0?1-atlasH:0);
                vertices.add(new Vertex(v[0],v[1],z,u,texV,0,0,side));
            }
        }
        return new ShieldMesh(vertices);
    }
}
