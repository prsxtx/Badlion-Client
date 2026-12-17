// Explicit CC0 rendering-only allowlist. This tool never copies modules, events, accounts, or installed profiles.
import {readFileSync,writeFileSync,mkdirSync} from 'node:fs';
import {resolve} from 'node:path';
const source=resolve(process.argv[2]??'C:/Users/TX/Desktop/adin-0.1/src/client/java/dev/koifih/client');
const target=resolve(import.meta.dirname,'../../oneclient-unified/runtime/src/main/java/org/badlion/titans/geometry');
mkdirSync(target,{recursive:true});
const files=['cosmetic/AtelierCollection','cosmetic/SeasonalCollection','render/cosmetic/CompanionMesh','render/cosmetic/SetCompanionMesh','render/cosmetic/AtelierCompanionMesh','render/cosmetic/SeasonalPets','cosmetic/ArtCatalog','render/WingsRenderer','render/ImportedWings','render/cosmetic/SeasonalWings','render/cosmetic/AtelierWings','render/cosmetic/SetArtwork','render/cosmetic/SeasonalArt','render/cape/CapeLayout','render/cape/CapeArt','render/font/GlyphImage','render/shield/ShieldMesh'];
for(const relative of files){
 let code=readFileSync(resolve(source,relative+'.java'),'utf8').replace(/\r\n/g,'\n');
 code=code.replace(/^package [^;]+;/,'package org.badlion.titans.geometry;\n// Adapted from Titans (CC0); original geometry and animation formulas.');
 code=code.replace(/^import (?:dev\.koifih|net\.minecraft|com\.mojang)[^;]+;\n/gm,'');
 code=code.replace(/^import lombok[^;]+;\n/gm,'').replace(/^@NoArgsConstructor[^\n]*\n/gm,'');
 code=code.replaceAll('Math.clamp(','Numbers.clamp(');
 code=code.replaceAll('SubmitNodeCollector','MeshBuffer').replaceAll('WardrobeRenderer','WardrobeGeometry');
 code=code.replaceAll('JsonParser.parseReader(r)','new JsonParser().parse(r)').replaceAll('JsonParser.parseReader(reader)','new JsonParser().parse(reader)').replaceAll('.getFirst()','.get(0)');
 code=code.replace(/Adin\.id\("([^"\n]+)"\)/g,(_,path)=>JSON.stringify('adin:'+path));
 code=code.replace('Adin.id("textures/wardrobe/"+id+".png")','("adin:textures/wardrobe/"+id+".png")');
 code=code.replace('||!SeasonalAccess.allowed(id)','');
 if(relative.endsWith('SetCompanionMesh')){
  code=code.replace('c.submitCustomGeometry(p,RenderTypes.entityTranslucent("adin:textures/wardrobe/white.png"),(entry,out)->{','{');
  code=code.replace('WardrobeGeometry.quad(entry,out,','WardrobeGeometry.quad(p,c,').replace('                });','                }');
 }
 code=code.replaceAll('dev.koifih.client.render.world.WorldBuffer','WorldBuffer').replaceAll('dev.koifih.client.render.cosmetic.SeasonalWings','SeasonalWings').replaceAll('dev.koifih.client.render.cosmetic.AtelierWings','AtelierWings').replaceAll('dev.koifih.client.cosmetic.ArtCatalog','ArtCatalog').replaceAll('dev.koifih.client.util.Colors','Colors').replaceAll('PremiumEffects.mix','Colors.mix');
 if(relative.endsWith('WingsRenderer')){
  const from=code.indexOf('    public static void render(WorldRenderEvent event)'),to=code.indexOf('    public static void geometry(',from);
  if(from<0||to<0)throw Error('Wing world hook boundary changed');code=code.slice(0,from)+code.slice(to);
  code=code.replace('Arrays.asList(Wings.IDS)','ArtCatalog.WINGS.stream().map(ArtCatalog.Design::id).toList()');
 }
 if(relative.endsWith('ArtCatalog'))code=code.replaceAll('Identifier','String').replace('String.parse(path) : Adin.id(path)','path : "adin:"+path');
 if(relative.endsWith('ImportedWings')){
  code=code.replaceAll('Identifier','String').replaceAll('Math.clamp(t[0],0,1)','Math.max(0,Math.min(1,t[0]))').replaceAll('Math.clamp(t[1],0,1)','Math.max(0,Math.min(1,t[1]))');
  const from=code.indexOf('    private static List<V> dragon()');
  if(from<0)throw Error('Dragon bake boundary changed');
  code=code.slice(0,from)+`    private static List<V> dragon() {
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
`;
 }
 code=code.replace('if(!SeasonalAccess.allowed(id))return true;','');
 code=code.replaceAll('dev.koifih.client.cosmetic.AtelierCollection','AtelierCollection').replaceAll('dev.koifih.client.cosmetic.SeasonalCollection','SeasonalCollection').replaceAll('dev.koifih.client.premium.PremiumEffects.mix','Colors.mix').replaceAll('dev.koifih.client.premium.Colors.mix','Colors.mix');
 if(relative.endsWith('SeasonalArt')){
  const from=code.indexOf('    private record Surface('),to=code.indexOf('    private static void pixel(',from);code=code.slice(0,from)+code.slice(to);
  const surface=code.indexOf('    public static Identifier texture(');code=code.slice(0,surface)+'    private SeasonalArt(){}\n}\n';
 }
 if(relative.endsWith('ShieldMesh')){
  code=code.replace(/^import org\.joml[^;]+;\n/gm,'').replace('    private final Vector3fc[] extents;\n','');
  const constructor=code.indexOf('    private ShieldMesh(List<Vertex> vertices)'),get=code.indexOf('    public static ShieldMesh get(',constructor);
  code=code.slice(0,constructor)+'    private ShieldMesh(List<Vertex> vertices){if(vertices.isEmpty()||vertices.size()>75000)throw new IllegalStateException("Shield model budget");this.vertices=List.copyOf(vertices);}\n'+code.slice(get);
  const extents=code.indexOf('    public Vector3fc[] extents()'),load=code.indexOf('    private static ShieldMesh load(',extents);
  code=code.slice(0,extents)+`    public MeshBuffer geometry(String texture){
        var output=new MeshBuffer();
        for(int i=0;i<vertices.size();i+=3){var a=vertex(vertices.get(i));var b=vertex(vertices.get(i+1));var c=vertex(vertices.get(i+2));output.face(texture,a,b,c,c,-1);}
        return output;
    }
    private static MeshBuffer.Vertex vertex(Vertex value){return new MeshBuffer.Vertex(new Vec3(value.x,value.y,value.z),value.u,value.v);}
`+code.slice(load);
 }
 if(/(?:dev\.koifih|net\.minecraft|com\.mojang|SeasonalAccess|Adin\.)/.test(code))throw Error('Unadapted dependency: '+relative);
 writeFileSync(resolve(target,relative.slice(relative.lastIndexOf('/')+1)+'.java'),code);
}
