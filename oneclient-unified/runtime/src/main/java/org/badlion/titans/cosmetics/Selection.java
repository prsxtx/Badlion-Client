package org.badlion.titans.cosmetics;

import com.google.gson.*;
import java.util.*;

/** Transfer allowlist: local account data, service authority and unrelated settings cannot be published. */
public final class Selection {
    // The Adin profile used as the visual reference has its shields set to 81%.
    public static final int DEFAULT_SHIELD_SIZE = 81;
    private final JsonObject value;
    private final int valueHash;
    private volatile String serialized;
    private volatile Selection withoutPremium;
    private static final Set<String> STYLE=Set.of("petSize","petOffset","petHeight","petAnimations","capeColor","shieldColor","petColor");
    private static final Set<String> SIZED=Set.of("cape","shield","wings","hat","companion","sword","bow");
    private static final Set<String> PREMIUM=Set.of("hologramEffect","trail","footprints","aura","welcome","shieldFx","material","charm","edition","petTrick","primary","secondary","petName","secondPet","badge","trickNonce","trickAge");
    public Selection(JsonObject input) {
        value=new JsonObject();
        for(String key:List.of("cape","shield","wings"))value.add(key,id(input,key,key));
        value.addProperty("shieldSize",number(input,"shieldSize",DEFAULT_SHIELD_SIZE,75,150));
        value.addProperty("wingsSize",number(input,"wingsSize",100,75,150));
        value.addProperty("wingsSpeed",number(input,"wingsSpeed",100,25,200));
        if(input.has("hologram")){
            if(input.get("hologram").isJsonNull())value.add("hologram",JsonNull.INSTANCE);
            else value.addProperty("hologram",HologramText.clean(input.get("hologram").getAsString()));
        }
        JsonObject wardrobe=new JsonObject(),source=input.has("wardrobe")&&!input.get("wardrobe").isJsonNull()?input.getAsJsonObject("wardrobe"):new JsonObject();
        for(String key:List.of("hat","companion","sword","bow","emote"))wardrobe.add(key,id(source,key,key));
        for(String key:List.of("hatColor","wingsColor","itemColor"))wardrobe.addProperty(key,number(source,key,0xFFFFFF,0,0xFFFFFF));
        wardrobe.addProperty("leftShoulder",bool(source,"leftShoulder",true));
        wardrobe.addProperty("emoteNonce",longNumber(source,"emoteNonce",0,0,9_007_199_254_740_991L));
        wardrobe.addProperty("emoteAge",number(source,"emoteAge",0,0,6000));
        if(source.has("style")&&!source.get("style").isJsonNull()){
            JsonObject inputStyle=source.getAsJsonObject("style"),style=new JsonObject();
            style.addProperty("petSize",number(inputStyle,"petSize",100,50,150));
            style.addProperty("petOffset",number(inputStyle,"petOffset",0,0,30));
            style.addProperty("petHeight",number(inputStyle,"petHeight",0,-20,20));
            style.addProperty("petAnimations",bool(inputStyle,"petAnimations",true));
            for(String key:List.of("capeColor","shieldColor","petColor"))style.addProperty(key,number(inputStyle,key,0xFFFFFF,0,0xFFFFFF));
            wardrobe.add("style",style);
        }
        value.add("wardrobe",wardrobe);
        JsonObject sizes = new JsonObject();
        if (input.has("sizes") && input.get("sizes").isJsonObject()) {
            JsonObject supplied = input.getAsJsonObject("sizes");
            for (var entry : supplied.entrySet()) {
                String key = entry.getKey();
                int separator = key.indexOf(':');
                if (separator < 1) continue;
                String kind = key.substring(0, separator);
                String id = key.substring(separator + 1);
                if (!SIZED.contains(kind) || CosmeticCatalog.get(kind, id) == null) continue;
                sizes.addProperty(key, number(supplied, key, defaultSize(kind), minSize(kind), 150));
            }
        }
        if (!sizes.entrySet().isEmpty()) value.add("sizes", sizes);
        if (input.has("hatPositions")) {
            JsonObject positions = new JsonObject();
            for (var entry : input.getAsJsonObject("hatPositions").entrySet()) {
                if (!CosmeticCatalog.contains("hat", entry.getKey())) continue;
                JsonObject supplied = entry.getValue().getAsJsonObject();
                JsonObject position = new JsonObject();
                for (String axis : List.of("x", "y", "z")) {
                    position.addProperty(axis, number(supplied, axis, 0, -16, 16));
                }
                positions.add(entry.getKey(), position);
            }
            if (!positions.entrySet().isEmpty()) value.add("hatPositions", positions);
        }
        value.add("premium",input.has("premium")&&!input.get("premium").isJsonNull()?premium(input.getAsJsonObject("premium")):JsonNull.INSTANCE);
        valueHash = value.hashCode();
    }
    public static Selection empty(){return new Selection(new JsonObject());}
    public static Selection parse(String text){return new Selection(new JsonParser().parse(text).getAsJsonObject());}
    public JsonObject json(){return copy(value);}
    public boolean hasPremium(){return !value.get("premium").isJsonNull();}
    JsonObject premiumAppearance(){return hasPremium()?value.getAsJsonObject("premium"):null;}
    public long trickNonce(){return hasPremium()?value.getAsJsonObject("premium").get("trickNonce").getAsLong():0;}
    public Selection withoutPremium(){if(!hasPremium()&&nullable(value,"hologram")==null)return this;Selection cached=withoutPremium;if(cached!=null)return cached;JsonObject clean=json();clean.add("premium",JsonNull.INSTANCE);clean.add("hologram",JsonNull.INSTANCE);return withoutPremium=new Selection(clean);}

    /** Keep only the appearance that can be reused before a new live response. */
    public Selection cachedAppearance() {
        JsonObject stable = json();
        stable.remove("premium");
        stable.remove("hologram");
        for(String kind:List.of("cape","shield"))if(StaffCosmetics.privateId(id(kind)))stable.add(kind,JsonNull.INSTANCE);
        JsonObject wardrobe = stable.getAsJsonObject("wardrobe");
        wardrobe.remove("emote");
        wardrobe.remove("emoteAge");
        wardrobe.remove("emoteNonce");
        JsonObject sizes = stable.getAsJsonObject("sizes");
        if (sizes != null) {
            Set<String> equipped = new HashSet<>();
            for (String kind : SIZED) {
                String key = sizeKey(kind);
                if (key != null) equipped.add(key);
            }
            sizes.entrySet().removeIf(entry -> !equipped.contains(entry.getKey()));
        }
        JsonObject hats = stable.getAsJsonObject("hatPositions");
        if (hats != null) hats.entrySet().removeIf(entry -> !entry.getKey().equals(wardrobeId("hat")));
        return new Selection(stable);
    }

    public boolean hasEquippedAppearance() {
        for (String kind : SIZED) if (sizeKey(kind) != null) return true;
        return false;
    }
    public Selection withHologram(String text){JsonObject updated=json();updated.addProperty("hologram",text);return new Selection(updated);}
    public JsonObject wardrobe(){return copy(value.getAsJsonObject("wardrobe"));}
    public String wardrobeId(String key){return nullable(value.getAsJsonObject("wardrobe"),key);}
    public int wardrobeNumber(String key){return value.getAsJsonObject("wardrobe").get(key).getAsInt();}
    public boolean leftShoulder(){return value.getAsJsonObject("wardrobe").get("leftShoulder").getAsBoolean();}
    public int styleNumber(String key,int fallback){JsonObject wardrobe=value.getAsJsonObject("wardrobe");if(!wardrobe.has("style"))return fallback;return number(wardrobe.getAsJsonObject("style"),key,fallback,-200,key.endsWith("Color")?0xFFFFFF:200);}
    public boolean petAnimations(){JsonObject wardrobe=value.getAsJsonObject("wardrobe");return !wardrobe.has("style")||bool(wardrobe.getAsJsonObject("style"),"petAnimations",true);}
    public String id(String key){return nullable(value,key);}
    public int number(String key){return value.get(key).getAsInt();}
    public static int minSize(String kind) { return kind.equals("companion") ? 50 : 75; }
    public static int defaultSize(String kind) { return kind.equals("shield") ? DEFAULT_SHIELD_SIZE : 100; }
    private String sizeKey(String kind) {
        if (!SIZED.contains(kind)) return null;
        String id = Set.of("cape", "shield", "wings").contains(kind) ? id(kind) : wardrobeId(kind);
        return id == null ? null : kind + ":" + id;
    }
    public int size(String kind) {
        String key = sizeKey(kind);
        int fallback = switch (kind) {
            case "shield" -> number("shieldSize");
            case "wings" -> number("wingsSize");
            case "companion" -> styleNumber("petSize", 100);
            default -> 100;
        };
        return key != null && value.has("sizes") ? number(value.getAsJsonObject("sizes"), key, fallback, minSize(kind), 150) : fallback;
    }
    public Selection withSize(String kind, int percent) {
        String key = sizeKey(kind);
        if (key == null) return this;
        JsonObject updated = json();
        JsonObject sizes = updated.has("sizes") ? updated.getAsJsonObject("sizes") : new JsonObject();
        sizes.addProperty(key, Math.max(minSize(kind), Math.min(150, percent)));
        updated.add("sizes", sizes);
        return new Selection(updated);
    }
    /** Offset of the currently selected hat, in Minecraft model pixels. Positive Y raises it. */
    public int hatPosition(String axis) {
        if (!Set.of("x", "y", "z").contains(axis)) throw new IllegalArgumentException("Unknown hat axis");
        String hat = wardrobeId("hat");
        if (hat == null || !value.has("hatPositions")) return 0;
        JsonObject positions = value.getAsJsonObject("hatPositions");
        return positions.has(hat) ? positions.getAsJsonObject(hat).get(axis).getAsInt() : 0;
    }
    public Selection withHatPosition(String axis, int pixels) {
        if (!Set.of("x", "y", "z").contains(axis) || pixels < -16 || pixels > 16) {
            throw new IllegalArgumentException("Invalid hat position");
        }
        String hat = wardrobeId("hat");
        if (hat == null) return this;
        JsonObject updated = json();
        JsonObject positions = updated.has("hatPositions") ? updated.getAsJsonObject("hatPositions") : new JsonObject();
        JsonObject position = positions.has(hat) ? positions.getAsJsonObject(hat) : new JsonObject();
        position.addProperty(axis, pixels);
        positions.add(hat, position);
        updated.add("hatPositions", positions);
        return new Selection(updated);
    }
    public Selection resetHatPosition() {
        String hat = wardrobeId("hat");
        if (hat == null || !value.has("hatPositions")) return this;
        JsonObject updated = json();
        JsonObject positions = updated.getAsJsonObject("hatPositions");
        positions.remove(hat);
        if (positions.entrySet().isEmpty()) updated.remove("hatPositions");
        return new Selection(updated);
    }
    public Selection withId(String kind,String id){JsonObject updated=json();if(Set.of("cape","shield","wings").contains(kind))updated.addProperty(kind,id);else updated.getAsJsonObject("wardrobe").addProperty(kind,id);return new Selection(updated);}
    public Selection withNumber(String key,int number){JsonObject updated=json();updated.addProperty(key,number);return new Selection(updated);}
    public Selection withWardrobeNumber(String key,int number){JsonObject updated=json();updated.getAsJsonObject("wardrobe").addProperty(key,number);return new Selection(updated);}
    public Selection withWardrobeLong(String key,long number){JsonObject updated=json();updated.getAsJsonObject("wardrobe").addProperty(key,number);return new Selection(updated);}
    public Selection withStyleNumber(String key,int number){JsonObject updated=json(),wardrobe=updated.getAsJsonObject("wardrobe"),style=wardrobe.has("style")?wardrobe.getAsJsonObject("style"):new JsonObject();style.addProperty(key,number);wardrobe.add("style",style);return new Selection(updated);}
    public Selection withLeftShoulder(boolean left){JsonObject updated=json();updated.getAsJsonObject("wardrobe").addProperty("leftShoulder",left);return new Selection(updated);}
    public Selection withPetAnimations(boolean enabled){JsonObject updated=json(),wardrobe=updated.getAsJsonObject("wardrobe"),style=wardrobe.has("style")?wardrobe.getAsJsonObject("style"):new JsonObject();style.addProperty("petAnimations",enabled);wardrobe.add("style",style);return new Selection(updated);}
    public Selection withLinkedColor(int color){
        JsonObject updated=json(),wardrobe=updated.getAsJsonObject("wardrobe"),style=wardrobe.has("style")?wardrobe.getAsJsonObject("style"):new JsonObject();
        for(String key:List.of("hatColor","wingsColor","itemColor"))wardrobe.addProperty(key,color);
        for(String key:List.of("capeColor","shieldColor","petColor"))style.addProperty(key,color);
        wardrobe.add("style",style);return new Selection(updated);
    }
    public Selection withPremiumOption(String key,JsonElement value){
        if(!PREMIUM.contains(key))throw new IllegalArgumentException("Unknown premium appearance setting");
        JsonObject updated=json(),premium=hasPremium()?updated.getAsJsonObject("premium"):new JsonObject();
        premium.add(key,value);updated.add("premium",premium);return new Selection(updated);
    }
    public Selection withoutLocked(Set<String> unlocked){
        boolean any=false;
        for(String key:List.of("cape","shield","wings"))any|=locked(id(key),unlocked);
        for(String key:List.of("hat","companion"))any|=locked(wardrobeId(key),unlocked);
        if(hasPremium())any|=locked(nullable(value.getAsJsonObject("premium"),"secondPet"),unlocked);
        if(!any)return this;
        JsonObject clean=json();
        for(String key:List.of("cape","shield","wings"))if(locked(nullable(clean,key),unlocked))clean.add(key,JsonNull.INSTANCE);
        JsonObject wardrobe=clean.getAsJsonObject("wardrobe");
        for(String key:List.of("hat","companion"))if(locked(nullable(wardrobe,key),unlocked))wardrobe.add(key,JsonNull.INSTANCE);
        if(!clean.get("premium").isJsonNull()){JsonObject p=clean.getAsJsonObject("premium");if(locked(nullable(p,"secondPet"),unlocked))p.add("secondPet",JsonNull.INSTANCE);}
        return new Selection(clean);
    }
    private static boolean locked(String id,Set<String> unlocked){String theme=CosmeticCatalog.seasonalTheme(id);return theme!=null&&!unlocked.contains(theme);}
    public static JsonObject copy(JsonObject value){return copyElement(value).getAsJsonObject();}
    private static JsonElement copyElement(JsonElement value){
        if(value.isJsonObject()){JsonObject out=new JsonObject();for(var entry:value.getAsJsonObject().entrySet())out.add(entry.getKey(),copyElement(entry.getValue()));return out;}
        if(value.isJsonArray()){JsonArray out=new JsonArray();for(JsonElement element:value.getAsJsonArray())out.add(copyElement(element));return out;}
        return value; // Gson primitives and JsonNull are immutable, including in the legacy API.
    }
    public static String nullable(JsonObject value,String key){return !value.has(key)||value.get(key).isJsonNull()?null:value.get(key).getAsString();}
    private static JsonElement id(JsonObject value,String key,String kind){String id=nullable(value,key);return id!=null&&CosmeticCatalog.contains(kind,id)?new JsonPrimitive(id):JsonNull.INSTANCE;}
    private static JsonObject premium(JsonObject input){
        JsonObject out=new JsonObject();
        Map<String,List<String>> options=Map.ofEntries(
            Map.entry("hologramEffect",List.of("none","gradient","rainbow","pulse")),Map.entry("trail",List.of("none","stars","blossoms","embers")),
            Map.entry("footprints",List.of("none","snow","light","paws")),Map.entry("aura",List.of("none","runes","orbit","halo")),
            Map.entry("welcome",List.of("none","stars","ripple","embers")),Map.entry("shieldFx",List.of("none","gears","flames","runes")),
            Map.entry("material",List.of("matte","metal","crystal","glow")),Map.entry("charm",List.of("none","star","crystal","lantern","comet")),
            Map.entry("edition",List.of("none","royal","eclipse","verdant","astral")),Map.entry("petTrick",List.of("none","wave","spin","bounce","sleep")));
        for(var option:options.entrySet()){
            String selected=input.has(option.getKey())?input.get(option.getKey()).getAsString():option.getValue().get(0);
            if(!option.getValue().contains(selected))throw new IllegalArgumentException("Unknown premium appearance setting");out.addProperty(option.getKey(),selected);
        }
        out.addProperty("primary",number(input,"primary",0xFFD369,0,0xFFFFFF));out.addProperty("secondary",number(input,"secondary",0x76D7FF,0,0xFFFFFF));
        String petName=input.has("petName")?input.get("petName").getAsString():"";
        petName=java.text.Normalizer.normalize(petName,java.text.Normalizer.Form.NFC).strip();
        if(petName.codePointCount(0,petName.length())>16||petName.codePoints().anyMatch(c->Character.isISOControl(c)||Set.of(Character.FORMAT,Character.PRIVATE_USE,Character.SURROGATE,Character.UNASSIGNED,Character.LINE_SEPARATOR,Character.PARAGRAPH_SEPARATOR).contains((byte)Character.getType(c))))throw new IllegalArgumentException("Invalid companion name");
        out.addProperty("petName",petName);out.add("secondPet",id(input,"secondPet","companion"));
        if(nullable(input,"secondPet")!=null&&out.get("secondPet").isJsonNull())throw new IllegalArgumentException("Unknown second companion");
        out.addProperty("badge",bool(input,"badge",true));out.addProperty("trickNonce",longNumber(input,"trickNonce",0,0,9_007_199_254_740_991L));out.addProperty("trickAge",number(input,"trickAge",0,0,6000));
        return out;
    }
    private static boolean bool(JsonObject value,String key,boolean fallback){if(!value.has(key))return fallback;JsonElement item=value.get(key);if(!item.isJsonPrimitive()||!item.getAsJsonPrimitive().isBoolean())throw new IllegalArgumentException("Invalid cosmetic boolean");return item.getAsBoolean();}
    private static int number(JsonObject value,String key,int fallback,int min,int max){return (int)longNumber(value,key,fallback,min,max);}
    private static long longNumber(JsonObject value,String key,long fallback,long min,long max){long result=value.has(key)?value.get(key).getAsBigDecimal().longValueExact():fallback;if(result<min||result>max)throw new IllegalArgumentException("Invalid cosmetic option "+key);return result;}
    @Override public String toString(){String cached=serialized;if(cached==null)serialized=cached=value.toString();return cached;}
    @Override public boolean equals(Object other){return other instanceof Selection selection&&value.equals(selection.value);}
    @Override public int hashCode(){return valueHash;}
}
