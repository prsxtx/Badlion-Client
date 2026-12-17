package org.badlion.titans.cosmetics;

import com.google.gson.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.badlion.titans.Rank;

/** In-memory public profiles expire; ranks use service time and premium authority has a shorter bound. */
public final class RemoteProfiles {
    public record Profile(Selection selection,Rank rank,Long rankExpiresAt,long serviceNow,long received,long expires,
                          boolean premiumEligible,long premiumValidNanos,JsonObject premium) {
        public long now(){return serviceNow+Math.max(0,(System.nanoTime()-received)/1_000_000);}
        public Rank effectiveRank(){return rankExpiresAt!=null&&rankExpiresAt<=now()?Rank.USER:rank;}
        public boolean premiumConfirmed(){return premiumEligible&&System.nanoTime()<premiumValidNanos;}
        @Override public Selection selection(){
            return premiumConfirmed()?selection:selection.withoutPremium();
        }
        public int emoteAge(){return selection.wardrobeId("emote")==null?6000:(int)Math.min(6000,selection.wardrobeNumber("emoteAge")+Math.max(0,(System.nanoTime()-received)/1_000_000));}
    }
    private final Map<UUID,Profile> values=new ConcurrentHashMap<>();
    private final Map<UUID, Activity> activity = new HashMap<>();
    public Profile get(UUID id){Profile value=values.get(id);return value!=null&&System.nanoTime()<value.expires?value:null;}
    public void clear(){values.clear();activity.clear();}
    public void retain(Collection<UUID> ids){values.keySet().retainAll(ids);activity.keySet().retainAll(ids);}
    public void accept(JsonObject envelope,Collection<UUID> requested){
        apply(parse(envelope, requested), requested);
    }

    public static Map<UUID, Profile> parse(JsonObject envelope, Collection<UUID> requested) {
        JsonObject profiles=envelope.getAsJsonObject("profiles");if(profiles==null||profiles.entrySet().size()>128)throw new IllegalArgumentException("Invalid player snapshot");
        long received=System.nanoTime(),now=envelope.getAsJsonObject("seasonal").get("now").getAsBigDecimal().longValueExact();
        Set<UUID> expected = new HashSet<>(requested);
        Map<UUID,Profile> next=new HashMap<>();
        for(var entry:profiles.entrySet()){
            UUID id=UUID.fromString(entry.getKey());if(!expected.contains(id))throw new IllegalArgumentException("Unexpected player identity");
            JsonObject value=entry.getValue().getAsJsonObject();
            try{
                Selection selection=new Selection(value);Long expiry=value.get("rankExpiresAt").isJsonNull()?null:value.get("rankExpiresAt").getAsBigDecimal().longValueExact();
                boolean eligible=value.has("premiumEligible")&&value.get("premiumEligible").getAsBoolean();
                long valid=value.has("premiumValidForMillis")?Math.max(0,Math.min(30000,value.get("premiumValidForMillis").getAsBigDecimal().longValueExact())):30000;
                if(!value.has("premiumValidForMillis")&&expiry!=null&&value.has("rank")&&!Rank.parse(value.get("rank").getAsString()).equals(Rank.USER))valid=Math.min(valid,Math.max(0,expiry-now));
                JsonObject premium=value.has("premium")&&!value.get("premium").isJsonNull()?Selection.copy(value.getAsJsonObject("premium")):null;
                next.put(id,new Profile(selection,Rank.parse(Selection.nullable(value,"rank")),expiry,now,received,received+120_000_000_000L,eligible,received+valid*1_000_000L,premium));
            }catch(RuntimeException invalid){ /* A malformed/new profile cannot hide the rest of the batch. */ }
        }
        return next;
    }

    public void apply(Map<UUID, Profile> snapshot, Collection<UUID> requested) {
        apply(snapshot, requested, System.nanoTime());
    }

    public void apply(Map<UUID, Profile> snapshot, Collection<UUID> requested, long requestStarted) {
        for (UUID id : requested) {
            Profile profile = snapshot.get(id);
            if (profile == null) values.remove(id);
            else {
                Activity current = activity.get(id);
                values.put(id, current != null && current.received() >= requestStarted ? overlay(profile, current) : profile);
            }
        }
    }

    public record Activity(String emote, long emoteNonce, int emoteAge, String trick, long trickNonce, int trickAge, long received) { }
    public record ActivityBatch(String cursor, Map<UUID, Activity> events) { }

    public static ActivityBatch parseActivity(JsonObject body, Collection<UUID> expected) {
        String cursor = body.get("cursor").getAsString();
        if (!cursor.matches("[a-f0-9]{32}/[0-9]{1,16}")) throw new IllegalArgumentException("Invalid activity cursor");
        var events = body.getAsJsonArray("events");
        if (events == null || events.size() > 1024) throw new IllegalArgumentException("Invalid activity batch");
        Set<UUID> allowed = new HashSet<>(expected);
        Map<UUID, Activity> next = new HashMap<>();
        long now = System.nanoTime();
        for (var item : events) {
            JsonObject value = item.getAsJsonObject();
            UUID id = UUID.fromString(value.get("player").getAsString());
            if (!allowed.contains(id)) throw new IllegalArgumentException("Unrequested activity player");
            String emote = Selection.nullable(value, "emote");
            if (emote != null && !CosmeticCatalog.contains("emote", emote)) throw new IllegalArgumentException("Unknown emote");
            String trick = value.get("petTrick").getAsString();
            if (!Set.of("none", "wave", "spin", "bounce", "sleep").contains(trick)) throw new IllegalArgumentException("Unknown pet trick");
            next.put(id, new Activity(emote, activityNumber(value, "emoteNonce", 9_007_199_254_740_991L),
                (int) activityNumber(value, "emoteAge", 6000), trick,
                activityNumber(value, "trickNonce", 9_007_199_254_740_991L), (int) activityNumber(value, "trickAge", 6000), now));
        }
        return new ActivityBatch(cursor, Map.copyOf(next));
    }

    private static long activityNumber(JsonObject value, String key, long maximum) {
        long number = value.get(key).getAsBigDecimal().longValueExact();
        if (number < 0 || number > maximum) throw new IllegalArgumentException("Invalid activity value");
        return number;
    }

    public void acceptActivity(ActivityBatch batch, Collection<UUID> requested) {
        for (UUID id : requested) {
            Activity action = batch.events().get(id);
            if (action == null) continue;
            activity.put(id, action);
            Profile profile = get(id);
            if (profile != null) values.put(id, overlay(profile, action));
        }
    }

    private static Profile overlay(Profile profile, Activity action) {
        long now = System.nanoTime();
        int elapsed = (int) Math.min(6000, Math.max(0, now - action.received()) / 1_000_000);
        Selection look = profile.selection().withId("emote", action.emote())
            .withWardrobeLong("emoteNonce", action.emoteNonce()).withWardrobeNumber("emoteAge", Math.min(6000, action.emoteAge() + elapsed));
        if (look.hasPremium()) look = look.withPremiumOption("petTrick", new JsonPrimitive(action.trick()))
            .withPremiumOption("trickNonce", new JsonPrimitive(action.trickNonce()))
            .withPremiumOption("trickAge", new JsonPrimitive(Math.min(6000, action.trickAge() + elapsed)));
        return new Profile(look, profile.rank(), profile.rankExpiresAt(), profile.now(), now, profile.expires(),
            profile.premiumEligible(), profile.premiumValidNanos(), profile.premium());
    }
}
