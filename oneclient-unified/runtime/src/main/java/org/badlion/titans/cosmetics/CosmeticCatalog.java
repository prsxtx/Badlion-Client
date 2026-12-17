package org.badlion.titans.cosmetics;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Original Titans selection IDs are independent of Minecraft mappings and rendering APIs. */
public final class CosmeticCatalog {
    public record Entry(String kind, String id, String label, String model, String anchor,
                        List<String> frames, int fps, boolean tintable, JsonObject data) {
        public String frame(double seconds) {
            return frames.isEmpty() ? null : frames.get(Math.floorMod((long)Math.floor(seconds * fps), frames.size()));
        }
    }
    private static final Map<String, Map<String, Entry>> ENTRIES = load();
    private static final Map<String, String> SEASONAL = seasonal();
    private CosmeticCatalog() {}
    public static List<Entry> entries(String kind) { var all=new ArrayList<Entry>(ENTRIES.getOrDefault(kind, Map.of()).values());all.addAll(StaffCosmetics.entries(kind));return List.copyOf(all); }
    public static Entry get(String kind, String id) { return id == null ? null : StaffCosmetics.privateId(id)?StaffCosmetics.get(kind,id):ENTRIES.getOrDefault(kind, Map.of()).get(id); }
    public static boolean contains(String kind, String id) { return id == null || StaffCosmetics.validId(kind,id) || get(kind,id) != null; }
    public static String seasonalTheme(String id) { return id == null ? null : SEASONAL.get(id); }
    public static JsonObject object(String resource) { return read(resource).getAsJsonObject(); }
    public static JsonElement read(String resource) {
        try (InputStream input = CosmeticCatalog.class.getResourceAsStream(resource)) {
            if (input == null) throw new IOException("Missing bundled resource");
            return new JsonParser().parse(new InputStreamReader(input, StandardCharsets.UTF_8));
        } catch (IOException error) { throw new IllegalStateException("Cannot load cosmetic catalog " + resource, error); }
    }
    private static Map<String, Map<String, Entry>> load() {
        Map<String, Map<String, Entry>> result = new LinkedHashMap<>();
        loadFile(result,"hat","/assets/adin/cosmetics/hats.json","designs");
        loadFile(result,"item","/assets/adin/cosmetics/items.json","designs");
        loadFile(result,"wings","/assets/adin/cosmetics/wings.json","designs");
        loadFile(result,"spray","/assets/adin/cosmetics/sprays.json","designs");
        loadFile(result,"cape","/assets/adin/capes/catalog.json","capes");
        loadFile(result,"shield","/assets/adin/shields/catalog.json","shields");
        JsonObject allowed = object("/META-INF/badlion/titans/catalog.json");
        for (String kind : List.of("cape","shield","wings","hat","companion","emote","spray")) {
            String key = kind.equals("wings") ? "wings" : kind + "s";
            JsonArray ids = allowed.getAsJsonArray(key);
            if (ids == null) continue;
            Map<String, Entry> group = result.computeIfAbsent(kind, ignored -> new LinkedHashMap<>());
            for (JsonElement element : ids) {
                String id = element.getAsString();
                if (!id.matches("[a-z0-9_/]+")) throw new IllegalStateException("Invalid bundled cosmetic ID");
                group.putIfAbsent(id, new Entry(kind,id,label(id),null,"body",List.of(),10,true,new JsonObject()));
            }
        }
        for (Entry item : result.get("item").values()) {
            String kind = item.data.get("kind").getAsString();
            result.computeIfAbsent(kind, ignored -> new LinkedHashMap<>()).put(item.id,item);
        }
        return Collections.unmodifiableMap(result);
    }
    private static void loadFile(Map<String,Map<String,Entry>> result,String kind,String file,String key) {
        Map<String,Entry> group = result.computeIfAbsent(kind, ignored -> new LinkedHashMap<>());
        for (JsonElement element : object(file).getAsJsonArray(key)) {
            JsonObject value = element.getAsJsonObject();
            String id=value.get("id").getAsString();
            List<String> frames=new ArrayList<>();
            JsonArray list=value.getAsJsonArray("frames");
            if(list!=null)for(JsonElement frame:list)frames.add(frame.getAsString());
            if(frames.isEmpty()&&value.has("texture"))frames.add(value.get("texture").getAsString());
            for(String frame:frames)if(!frame.matches("adin:textures/[a-zA-Z0-9_./-]+\\.png")||frame.contains(".."))throw new IllegalStateException("Unbundled cosmetic texture");
            String model=string(value,"model",null);
            if(model!=null&&model.contains(":"))resource(model);
            Entry entry=new Entry(kind,id,string(value,"label",label(id)),model,string(value,"anchor","head"),
                List.copyOf(frames),Math.max(1,Math.min(60,value.has("fps")?value.get("fps").getAsInt():10)),
                value.has("tintable")&&value.get("tintable").getAsBoolean(),value);
            if(group.putIfAbsent(id,entry)!=null)throw new IllegalStateException("Duplicate cosmetic ID: "+id);
        }
    }
    public static String resource(String identifier) {
        if(!identifier.matches("adin:[a-zA-Z0-9_./-]+")||identifier.contains(".."))throw new IllegalArgumentException("Unbundled cosmetic resource");
        return "/assets/adin/"+identifier.substring(5);
    }
    private static String string(JsonObject value,String key,String fallback){return value.has(key)&&!value.get(key).isJsonNull()?value.get(key).getAsString():fallback;}
    private static String label(String id) {
        if (id.equals("adin")) return "Titans";
        if (id.equals("adin_animated")) return "Titans Animated";
        String plain = id.substring(id.lastIndexOf('/') + 1).replace('_', ' ');
        return plain.isEmpty() ? id : Character.toUpperCase(plain.charAt(0)) + plain.substring(1);
    }
    private static Map<String,String> seasonal(){
        Map<String,String> ids=new HashMap<>();
        for(JsonElement value:read("/assets/adin/cosmetics/seasonal.json").getAsJsonArray()){
            JsonObject theme=value.getAsJsonObject();if(!theme.get("newYear").getAsBoolean())continue;
            String id=theme.get("id").getAsString();
            for(String selected:List.of("collection/titans_"+id,"titans_"+id,"festive_"+id,"festive_"+id+"_pet"))ids.put(selected,id);
        }
        return Map.copyOf(ids);
    }
}
