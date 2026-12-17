package org.badlion.titans.geometry;
// Adapted from Titans (CC0); original geometry and animation formulas.
import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
/** Ten coordinated original collections; stable IDs are shared with the service whitelist. */
public final class AtelierCollection {
    public record Theme(String id,String label,String hat,String pet,int primary,int secondary,int metal){}
    public static final List<Theme> ALL=load();
    public static final List<String> IDS=ALL.stream().map(Theme::id).toList();
    public static Theme theme(String id){return ALL.stream().filter(t->t.id().equals(id)).findFirst().orElse(null);}
    public static int index(String id){return IDS.indexOf(id.replaceFirst("^atelier_","").replaceFirst("_pet$",""));}
    private static List<Theme> load(){try(var in=Objects.requireNonNull(AtelierCollection.class.getResourceAsStream("/assets/adin/cosmetics/atelier.json"));var r=new InputStreamReader(in,StandardCharsets.UTF_8)){
        var out=new ArrayList<Theme>();for(var v:new JsonParser().parse(r).getAsJsonArray()){var o=v.getAsJsonObject();out.add(new Theme(o.get("id").getAsString(),o.get("label").getAsString(),o.get("hat").getAsString(),o.get("pet").getAsString(),o.get("primary").getAsInt(),o.get("secondary").getAsInt(),o.get("metal").getAsInt()));}return List.copyOf(out);
    }catch(IOException e){throw new IllegalStateException(e);}}
    private AtelierCollection(){}
}
