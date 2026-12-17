package org.badlion.titans.cosmetics;

import com.google.gson.*;
import java.util.UUID;

/** Local appearance preferences only. UUIDs here never grant online permissions. */
public final class CosmeticAccounts {
    private final JsonObject profiles;
    public CosmeticAccounts(String source) {
        profiles = new JsonParser().parse(source).getAsJsonObject();
        for (var entry : profiles.entrySet()) UUID.fromString(entry.getKey());
    }
    public JsonObject get(UUID owner) {
        JsonElement saved = profiles.get(owner.toString());
        return saved == null ? new JsonObject() : Selection.copy(saved.getAsJsonObject());
    }
    public void put(UUID owner, JsonObject preferences) {
        profiles.add(owner.toString(), Selection.copy(preferences));
    }
    public JsonObject activate(UUID owner, UUID previousOwner, JsonObject previousPreferences) {
        if (previousOwner != null) put(previousOwner, previousPreferences);
        else if (isEmpty()) put(owner, previousPreferences);
        return get(owner);
    }
    public boolean isEmpty() { return profiles.entrySet().isEmpty(); }
    @Override public String toString() { return profiles.toString(); }
}
