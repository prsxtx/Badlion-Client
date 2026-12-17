package org.badlion.titans.geometry;

import com.google.gson.*;
import java.util.*;
import org.badlion.titans.cosmetics.CosmeticCatalog;

/** Original font metrics, parsed explicitly so old Gson does not need Java record reflection. */
final class Font {
    record Bounds(float left,float top,float right,float bottom){}
    record Glyph(int unicode,float advance,Bounds planeBounds,Bounds atlasBounds){}
    private final Map<Integer,Glyph> glyphs=new HashMap<>();private final Map<Long,Float> kerning=new HashMap<>();private final float distanceRange;
    private Font(){
        JsonObject data=CosmeticCatalog.object("/assets/adin/fonts/comfortaa-bold.json");distanceRange=data.getAsJsonObject("atlas").get("distanceRange").getAsFloat();
        for(JsonElement element:data.getAsJsonArray("glyphs")){JsonObject g=element.getAsJsonObject();int code=g.get("unicode").getAsInt();glyphs.put(code,new Glyph(code,g.get("advance").getAsFloat(),bounds(g,"planeBounds"),bounds(g,"atlasBounds")));}
        JsonArray pairs=data.getAsJsonArray("kerning");if(pairs!=null)for(JsonElement element:pairs){JsonObject p=element.getAsJsonObject();kerning.put(pair(p.get("unicode1").getAsInt(),p.get("unicode2").getAsInt()),p.get("advance").getAsFloat());}
        if(!glyphs.containsKey((int)'?'))throw new IllegalStateException("Missing font fallback");
    }
    private static Bounds bounds(JsonObject glyph,String key){if(!glyph.has(key)||glyph.get(key).isJsonNull())return null;JsonObject b=glyph.getAsJsonObject(key);return new Bounds(b.get("left").getAsFloat(),b.get("top").getAsFloat(),b.get("right").getAsFloat(),b.get("bottom").getAsFloat());}
    float distanceRange(){return distanceRange;}Glyph glyph(int code){return glyphs.getOrDefault(code,glyphs.get((int)'?'));}float kerning(int a,int b){return kerning.getOrDefault(pair(a,b),0f);}
    private static long pair(int a,int b){return ((long)a<<32)|(b&0xffffffffL);}
    static Font load(){return new Font();}
}
