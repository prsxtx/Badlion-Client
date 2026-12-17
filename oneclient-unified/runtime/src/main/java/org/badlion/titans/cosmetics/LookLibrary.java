package org.badlion.titans.cosmetics;

import com.google.gson.*;
import java.util.*;

/** Local named looks use the same validated selection format on all versions. No identity or entitlements. */
public final class LookLibrary {
    public record Outfit(String id,String name,Selection look){}
    private final List<Outfit> outfits;
    public LookLibrary(){outfits=new ArrayList<>();}
    public LookLibrary(String saved){
        this();if(saved.length()>1_048_576)throw new IllegalArgumentException("Outfit library too large");
        JsonArray array=new JsonParser().parse(saved).getAsJsonArray();if(array.size()>100)throw new IllegalArgumentException("Too many outfits");
        Set<String> ids=new HashSet<>();
        for(JsonElement value:array){JsonObject item=value.getAsJsonObject();String id=item.get("id").getAsString(),name=cleanName(item.get("name").getAsString());
            UUID.fromString(id);if(!ids.add(id))throw new IllegalArgumentException("Duplicate outfit ID");
            outfits.add(new Outfit(id,name,new Selection(item.getAsJsonObject("look"))));}
    }
    public List<Outfit> outfits(){return List.copyOf(outfits);}
    public Outfit save(String name,Selection look){if(outfits.size()>=100)throw new IllegalArgumentException("100 outfits maximum");Outfit outfit=new Outfit(UUID.randomUUID().toString(),cleanName(name),look);outfits.add(outfit);return outfit;}
    public void remove(String id){outfits.removeIf(value->value.id.equals(id));}
    public static String exportLook(Selection selection){JsonObject object=new JsonObject();object.addProperty("format","titans-look-v1");object.add("look",selection.json());return object.toString();}
    public static Selection importLook(String text){if(text==null||text.length()>32768)throw new IllegalArgumentException("Invalid look size");JsonObject object=new JsonParser().parse(text).getAsJsonObject();if(!object.has("format")||!object.get("format").getAsString().equals("titans-look-v1"))throw new IllegalArgumentException("Clipboard does not contain a Titans look");return new Selection(object.getAsJsonObject("look"));}
    private static String cleanName(String value){String name=value.strip();if(name.isEmpty()||name.length()>32||name.codePoints().anyMatch(Character::isISOControl))throw new IllegalArgumentException("Use an outfit name of 1–32 characters");return name;}
    @Override public String toString(){JsonArray array=new JsonArray();for(Outfit outfit:outfits){JsonObject item=new JsonObject();item.addProperty("id",outfit.id);item.addProperty("name",outfit.name);item.add("look",outfit.look.json());array.add(item);}return array.toString();}
}
