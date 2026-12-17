package org.badlion.titans.geometry;
// Adapted from Titans (CC0); original geometry and animation formulas.

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Local Wavefront meshes and sprite atlases, articulated about the player's shoulders. */
public final class ImportedWings {
    private record V(double x, double y, double z, float u, float v) { }
    private static final Map<String,List<V>> MESHES = new HashMap<>();
    private record MeshPart(String texture,List<V> vertices) { }
    private static final Map<String,List<MeshPart>> DESIGNS=new HashMap<>();
    private ImportedWings() { }
    public static void render(WorldBuffer buffer, ArtCatalog.Design design, Vec3 origin, Vec3 right, Vec3 back, double time, double flap, int size) {
        if (design.type().equals("sprite")) {
            int frame = Math.floorMod((int)Math.floor(time * 12), design.rows() * design.pages().size());
            float v0 = (frame % design.rows()) / (float)design.rows(), v1 = v0 + 1f / design.rows();
            for (int side : new int[]{-1,1}) {
                float u0 = side < 0 ? 0 : .5f;
                var points = List.of(new V(.08,.7,0,u0,v0),new V(1.5,.7,0,u0+.5f,v0),new V(1.5,-.7,0,u0+.5f,v1),new V(.08,-.7,0,u0,v1));
                emit(buffer,design.pages().get(frame/design.rows()),points,origin,right,back,side,flap,size);
            }
            return;
        }
        if (design.type().equals("dragon")) {
            var mesh = MESHES.computeIfAbsent("dragon", ignored -> dragon());
            for (int side : new int[]{-1,1}) emit(buffer,design.pages().get(0),mesh,origin,right,back,side,flap,size);
            return;
        }
        for(var part:DESIGNS.computeIfAbsent(design.id(),ignored -> prepare(design)))
            for(int side:new int[]{-1,1})emit(buffer,part.texture(),part.vertices(),origin,right,back,side,flap,size);
    }
    private static List<MeshPart> prepare(ArtCatalog.Design design) {
        var parts=design.parts().stream().map(p->MESHES.computeIfAbsent(p.model(),ImportedWings::obj)).toList();
        double minZ=parts.stream().flatMap(List::stream).mapToDouble(V::z).min().orElse(0);
        double maxZ=parts.stream().flatMap(List::stream).mapToDouble(V::z).max().orElse(0);
        double center=(minZ+maxZ)/2;var result=new ArrayList<MeshPart>();
        for(int i=0;i<parts.size();i++)result.add(new MeshPart(design.parts().get(i).texture(),parts.get(i).stream()
            .map(v->new V(Math.abs(v.x)*.1,v.y*.1,(v.z-center)*.1,v.u,v.v)).toList()));
        return List.copyOf(result);
    }

    private static void emit(WorldBuffer buffer, String texture, List<V> mesh, Vec3 origin, Vec3 right, Vec3 back, int side, double flap, int size) {
        double scale=size/100.0, c=Math.cos(flap),s=Math.sin(flap);
        for(int i=0;i+3<mesh.size();i+=4) {
            var vertices=new WorldBuffer.TextureVertex[4];
            for(int j=0;j<4;j++) {
                var v=mesh.get(i+j); var point=origin.add(right.scale(side*v.x*c*scale)).add(back.scale((v.z+v.x*s)*scale)).add(0,v.y*scale,0);
                vertices[j]=new WorldBuffer.TextureVertex(point,v.u,v.v);
            }
            buffer.texturedQuad(texture,vertices[0],vertices[1],vertices[2],vertices[3],-1);
        }
    }
    private static List<V> obj(String resource) {
        if(!resource.matches("adin:models/wings/[a-z0-9_]+\\.obj"))throw new IllegalArgumentException("Invalid bundled wing model");
        var points=new ArrayList<Vec3>();var uv=new ArrayList<float[]>();var result=new ArrayList<V>();
        try(var input=Objects.requireNonNull(ImportedWings.class.getResourceAsStream("/assets/adin/"+resource.substring(5)));
            var reader=new BufferedReader(new InputStreamReader(input,StandardCharsets.UTF_8))) {
            String line;
            while((line=reader.readLine())!=null) {
                var fields=line.trim().split("\\s+"); if(fields.length<2)continue;
                if(fields[0].equals("v"))points.add(new Vec3(Double.parseDouble(fields[1]),Double.parseDouble(fields[2]),Double.parseDouble(fields[3])));
                else if(fields[0].equals("vt"))uv.add(new float[]{Float.parseFloat(fields[1]),Float.parseFloat(fields[2])});
                else if(fields[0].equals("f")) {
                    var face=new ArrayList<V>();
                    for(int i=1;i<fields.length;i++) {
                        var indices=fields[i].split("/");var p=points.get(index(indices[0],points.size()));var t=uv.get(index(indices[1],uv.size()));
                        // Wavefront uses a bottom-left texture origin.
                        face.add(new V(p.x,p.y,p.z,Numbers.clamp(t[0],0,1),1-Numbers.clamp(t[1],0,1)));
                    }
                    for(int i=1;i+1<face.size();i++)result.addAll(List.of(face.get(0),face.get(i),face.get(i+1),face.get(i+1)));
                }
            }
        }catch(Exception error){throw new IllegalStateException("Cannot read wing model "+resource,error);}
        if(result.isEmpty())throw new IllegalStateException("Empty wing mesh");return List.copyOf(result);
    }
    private static int index(String value,int size){int n=Integer.parseInt(value);return n<0?size+n:n-1;}
    private static List<V> dragon() {
        // Canonical baked left-wing dimensions/atlas (256x256). The reference resets its root pose.
        // Model-space conversion matches the reference bake: abs(x)*.2, -z*.2, y*.2 after /16.
        List<V> vertices=new ArrayList<>();
        dragonBox(vertices,0,-4,-4,56,8,8,112,88);
        dragonBox(vertices,0,0,2,56,0,56,-56,88);
        dragonBox(vertices,56,-2,-2,56,4,4,112,136);
        dragonBox(vertices,56,0,2,56,0,56,-56,144);
        return List.copyOf(vertices);
    }
    private static void dragonBox(List<V> out,double x,double y,double z,double dx,double dy,double dz,int u,int v) {
        double[][] p={{x,y,z},{x+dx,y,z},{x+dx,y+dy,z},{x,y+dy,z},{x,y,z+dz},{x+dx,y,z+dz},{x+dx,y+dy,z+dz},{x,y+dy,z+dz}};
        int[][] faces={{5,1,2,6},{0,4,7,3},{5,4,0,1},{2,3,7,6},{1,0,3,2},{4,5,6,7}};
        double[][] uv={{u+dz+dx,v+dz,u+dz+dx+dz,v+dz+dy},{u,v+dz,u+dz,v+dz+dy},{u+dz,v,u+dz+dx,v+dz},{u+dz+dx,v+dz,u+dz+dx+dx,v},{u+dz,v+dz,u+dz+dx,v+dz+dy},{u+dz+dx+dz,v+dz,u+dz+dx+dz+dx,v+dz+dy}};
        for(int i=0;i<6;i++)for(int j=3;j>=0;j--){double[] q=p[faces[i][j]];double uu=(j==0||j==3)?uv[i][2]:uv[i][0],vv=j<2?uv[i][1]:uv[i][3];out.add(new V(Math.abs(q[0])*.0125,-q[2]*.0125,q[1]*.0125,(float)(uu/256),(float)(vv/256)));}
    }
}
