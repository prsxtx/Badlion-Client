package org.badlion.titans.cosmetics;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Adapted from Titans ObjMesh (CC0). Immutable geometry feeds every renderer adapter. */
public final class ObjMesh {
    public record Vertex(float x,float y,float z,float u,float v,float nx,float ny,float nz){}
    private static final Map<String,ObjMesh> CACHE=new LinkedHashMap<>(32,.75f,true){@Override protected boolean removeEldestEntry(Map.Entry<String,ObjMesh> entry){return size()>64;}};
    private final List<Vertex> vertices;
    private ObjMesh(List<Vertex> vertices){this.vertices=List.copyOf(vertices);}
    public List<Vertex> vertices(){return vertices;}
    public int triangles(){return vertices.size()/4;}
    public static synchronized ObjMesh get(String identifier){return get(identifier,0);}
    public static synchronized ObjMesh get(String identifier,int detail){
        int level=Math.max(0,Math.min(2,detail));
        if(level>0&&ObjMesh.class.getResource(resource(identifier,level))==null)level=0;
        final int selected=level;
        return CACHE.computeIfAbsent(identifier+"#"+selected,ignored->load(identifier,selected));
    }
    public static synchronized void clear(){CACHE.clear();}
    private static String resource(String identifier,int level){return CosmeticCatalog.resource(level==0?identifier:identifier.replace("adin:models/","adin:models/lod/"+level+"/"));}
    private static ObjMesh load(String identifier,int level){
        if(!identifier.matches("adin:models/wardrobe/[a-z0-9_/]+\\.obj"))throw new IllegalArgumentException("Unbundled cosmetic model");
        List<float[]> points=new ArrayList<>(),uv=new ArrayList<>();List<Vertex> result=new ArrayList<>();
        try(var input=ObjMesh.class.getResourceAsStream(resource(identifier,level))){
            if(input==null)throw new IOException("Missing model");
            try(var reader=new BufferedReader(new InputStreamReader(input,StandardCharsets.UTF_8))){
                for(String line;(line=reader.readLine())!=null;){
                    String[] fields=line.trim().split("\\s+");if(fields.length<2)continue;
                    if(fields[0].equals("v")){float[] p={Float.parseFloat(fields[1]),Float.parseFloat(fields[2]),Float.parseFloat(fields[3])};for(float f:p)if(!Float.isFinite(f))throw new IOException("Nonfinite model");points.add(p);}
                    else if(fields[0].equals("vt")){float u=Float.parseFloat(fields[1]),v=Float.parseFloat(fields[2]);if(!Float.isFinite(u)||!Float.isFinite(v))throw new IOException("Nonfinite UV");uv.add(new float[]{u,v});}
                    else if(fields[0].equals("f")){
                        List<float[]> face=new ArrayList<>();
                        for(int i=1;i<fields.length;i++){String[] ids=fields[i].split("/",-1);float[] p=points.get(index(ids[0],points.size())),t=ids.length>1&&!ids[1].isEmpty()?uv.get(index(ids[1],uv.size())):new float[]{.5f,.5f};face.add(new float[]{p[0],p[1],p[2],t[0],identifier.contains("/hats/")?t[1]:1-t[1]});}
                        for(int i=1;i+1<face.size();i++){
                            float[] a=face.get(0),b=face.get(i),c=face.get(i+1);
                            float abx=b[0]-a[0],aby=b[1]-a[1],abz=b[2]-a[2],acx=c[0]-a[0],acy=c[1]-a[1],acz=c[2]-a[2];
                            float nx=aby*acz-abz*acy,ny=abz*acx-abx*acz,nz=abx*acy-aby*acx,length=(float)Math.sqrt(nx*nx+ny*ny+nz*nz);
                            if(length<1e-6f)continue;
                            for(float[] p:List.of(a,b,c,c))result.add(new Vertex(p[0],p[1],p[2],p[3],p[4],nx/length,ny/length,nz/length));
                            if(result.size()>400000)throw new IOException("Model budget exceeded");
                        }
                    }
                    if(points.size()>300000||uv.size()>300000)throw new IOException("Model budget exceeded");
                }
            }
        }catch(Exception error){throw new IllegalStateException("Invalid bundled model "+identifier,error);}
        if(result.isEmpty())throw new IllegalStateException("Empty bundled model "+identifier);return new ObjMesh(result);
    }
    private static int index(String value,int size){int n=Integer.parseInt(value),i=n<0?size+n:n-1;if(i<0||i>=size)throw new IllegalArgumentException("OBJ index");return i;}
}
