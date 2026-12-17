package org.badlion.titans.geometry;
// Adapted from Titans (CC0); original geometry and animation formulas.
import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
/** Bundled festive collections. Release authority comes from the service, never the PC calendar. */
public final class SeasonalCollection {
    public record Theme(String id,String label,String hat,String pet,int primary,int secondary,int metal,boolean newYear){}
    public static final List<Theme> ALL=load();
    public static final List<String> IDS=ALL.stream().map(Theme::id).toList();
    public static Theme theme(String id){return ALL.stream().filter(t->t.id().equals(id)).findFirst().orElse(null);}
    public static Theme asset(String id){if(id==null)return null;return ALL.stream().filter(t->id.equals("collection/titans_"+t.id())||id.equals("titans_"+t.id())||id.equals("festive_"+t.id())||id.equals("festive_"+t.id()+"_pet")).findFirst().orElse(null);}
    private static List<Theme> load(){try(var in=Objects.requireNonNull(SeasonalCollection.class.getResourceAsStream("/assets/adin/cosmetics/seasonal.json"));var r=new InputStreamReader(in,StandardCharsets.UTF_8)){
        var out=new ArrayList<Theme>();for(var v:new JsonParser().parse(r).getAsJsonArray()){var o=v.getAsJsonObject();out.add(new Theme(o.get("id").getAsString(),o.get("label").getAsString(),o.get("hat").getAsString(),o.get("pet").getAsString(),o.get("primary").getAsInt(),o.get("secondary").getAsInt(),o.get("metal").getAsInt(),o.get("newYear").getAsBoolean()));}return List.copyOf(out);
    }catch(IOException e){throw new IllegalStateException(e);}}
    private SeasonalCollection(){}
}
