package org.badlion.titans;

import com.google.gson.*;
import java.util.*;

/** Bounded, immutable friend/workspace data. It never supplies rank or premium authority. */
public final class SocialState {
    public record Person(UUID uuid, String name, boolean online) {}
    public record Point(String world, String dimension, int x, int y, int z, String name, String by) {}
    public record Material(String item, int count, int done) {}
    public record Party(String id, String name, UUID leader, Map<UUID,String> members, List<UUID> invites,
                        List<Point> points, List<Material> materials, int revision, long expiresAt, boolean invited) {}
    private final List<Person> friends, incoming, outgoing;
    private final List<Party> parties;
    private final boolean visible;

    private SocialState(JsonObject social, JsonObject groups, UUID owner) {
        friends=people(social,"friends"); incoming=people(social,"incoming"); outgoing=people(social,"outgoing");
        visible=bool(social,"visible");
        List<Party> result=new ArrayList<>();Set<String> ids=new HashSet<>();
        for(JsonElement element:array(groups,"parties",500)) {
            JsonObject p=element.getAsJsonObject();String id=text(p,"id",12,true);
            if(!id.matches("[A-Za-z0-9_-]{12}")||!ids.add(id))throw new IllegalArgumentException("Invalid party ID");
            String name=text(p,"name",32,true);UUID leader=id(p,"leader");
            boolean invited=p.has("invited")&&bool(p,"invited");
            int revision=integer(p,"revision",1,Integer.MAX_VALUE);long expires=p.get("expiresAt").getAsBigDecimal().longValueExact();
            if(expires<0)throw new IllegalArgumentException("Invalid party expiry");
            Map<UUID,String> members=new LinkedHashMap<>();List<UUID> invites=new ArrayList<>();List<Point> points=new ArrayList<>();List<Material> materials=new ArrayList<>();
            if(!invited) {
                JsonObject raw=p.getAsJsonObject("members");if(raw.entrySet().size()>8)throw new IllegalArgumentException("Party member limit");
                for(var entry:raw.entrySet()) {UUID member=canonicalId(entry.getKey());String player=entry.getValue().getAsString();if(!player.matches("[A-Za-z0-9_]{1,16}"))throw new IllegalArgumentException("Invalid member name");members.put(member,player);}
                if(!members.containsKey(owner)||!members.containsKey(leader))throw new IllegalArgumentException("Party identity mismatch");
                for(JsonElement invite:array(p,"invites",8)) {UUID member=canonicalId(invite.getAsString());if(invites.contains(member)||members.containsKey(member))throw new IllegalArgumentException("Invalid party invitation");invites.add(member);}
                if(members.size()+invites.size()>8)throw new IllegalArgumentException("Party capacity");
                for(JsonElement value:array(p,"points",20))points.add(point(value.getAsJsonObject()));
                for(JsonElement value:array(p,"materials",32))materials.add(material(value.getAsJsonObject()));
            }
            result.add(new Party(id,name,leader,Collections.unmodifiableMap(members),List.copyOf(invites),List.copyOf(points),List.copyOf(materials),revision,expires,invited));
        }
        parties=List.copyOf(result);
    }
    public static SocialState parse(JsonObject friends,JsonObject parties,UUID owner) {
        if(owner==null)throw new IllegalArgumentException("Account required");
        try{return new SocialState(friends,parties,owner);}catch(RuntimeException invalid){throw new IllegalArgumentException("Invalid friend/workspace response",invalid);}
    }
    public List<Person> friends(){return friends;}
    public List<Person> incoming(){return incoming;}
    public List<Person> outgoing(){return outgoing;}
    public List<Party> parties(){return parties;}
    public boolean visible(){return visible;}
    public static Point point(JsonObject value) {
        String world=text(value,"world",64,true),dimension=text(value,"dimension",80,true);
        if(!world.matches("[a-f0-9]{64}")||!dimension.matches("minecraft:(overworld|the_nether|the_end)"))throw new IllegalArgumentException("Invalid shared waypoint scope");
        return new Point(world,dimension,integer(value,"x",-30_000_000,30_000_000),integer(value,"y",-4096,4096),integer(value,"z",-30_000_000,30_000_000),text(value,"name",48,true),value.has("by")?text(value,"by",16,true):"");
    }
    public static Material material(JsonObject value) {
        String item=text(value,"item",90,true);if(!item.matches("minecraft:[a-z0-9_]{1,80}"))throw new IllegalArgumentException("Invalid material ID");
        int count=integer(value,"count",1,1_000_000);return new Material(item,count,integer(value,"done",0,count));
    }
    private static List<Person> people(JsonObject object,String key) {
        List<Person> result=new ArrayList<>();Set<UUID> ids=new HashSet<>();
        for(JsonElement value:array(object,key,100)) {
            JsonObject person=value.getAsJsonObject();UUID id=id(person,"uuid");String name=text(person,"name",16,true);
            if(!name.matches("[A-Za-z0-9_]{1,16}")||!ids.add(id))throw new IllegalArgumentException("Invalid friend identity");
            result.add(new Person(id,name,person.has("online")&&bool(person,"online")));
        }
        return List.copyOf(result);
    }
    private static JsonArray array(JsonObject object,String key,int limit) {JsonArray array=object.getAsJsonArray(key);if(array.size()>limit)throw new IllegalArgumentException("Response list limit");return array;}
    private static boolean bool(JsonObject object,String key) {JsonPrimitive value=object.getAsJsonPrimitive(key);if(!value.isBoolean())throw new IllegalArgumentException("Boolean required");return value.getAsBoolean();}
    private static int integer(JsonObject object,String key,int min,int max) {JsonPrimitive value=object.getAsJsonPrimitive(key);if(!value.isNumber())throw new IllegalArgumentException("Integer required");int n=value.getAsBigDecimal().intValueExact();if(n<min||n>max)throw new IllegalArgumentException("Integer out of range");return n;}
    private static UUID id(JsonObject object,String key){return canonicalId(object.get(key).getAsString());}
    private static UUID canonicalId(String value){UUID id=UUID.fromString(value);if(!id.toString().equals(value))throw new IllegalArgumentException("Canonical UUID required");return id;}
    private static String text(JsonObject object,String key,int max,boolean required) {
        JsonPrimitive value=object.getAsJsonPrimitive(key);if(!value.isString())throw new IllegalArgumentException("Text required");String s=value.getAsString();
        if(s.length()>max||required&&s.isBlank()||s.codePoints().anyMatch(c->Character.isISOControl(c)||c==0xa7||Character.getType(c)==Character.FORMAT))throw new IllegalArgumentException("Invalid text");return s;
    }
}
