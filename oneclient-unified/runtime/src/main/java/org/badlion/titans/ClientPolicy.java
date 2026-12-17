package org.badlion.titans;

import com.google.gson.JsonObject;
import java.util.Map;
import java.util.Set;
import java.util.HashMap;

/** Optional extension of a fresh, identity-verified account response; old servers retain defaults. */
public final class ClientPolicy {
    public static final Set<String> MODULES = Set.of("autotool", "fastbreak", "scaffold", "backtrack", "tickbase", "tpaura", "triggerbot", "aimbot", "chams", "esp", "eagle", "keepsprint", "nojumpdelay", "reach", "nohitdelay", "velocity");
    public static final Set<String> FEATURES = Set.of("cosmeticEffects", "clothCapes", "sprays", "performanceRecording");
    private final Map<String, Boolean> permissions, features;
    private ClientPolicy(Map<String, Boolean> permissions, Map<String, Boolean> features) {
        this.permissions = Map.copyOf(permissions); this.features = Map.copyOf(features);
    }
    public static ClientPolicy parse(JsonObject account) {
        if (!account.has("policy")) return new ClientPolicy(Map.of(), Map.of());
        JsonObject policy = account.getAsJsonObject("policy");
        return new ClientPolicy(read(policy.getAsJsonObject("permissions"), MODULES), read(policy.getAsJsonObject("features"), FEATURES));
    }
    private static Map<String, Boolean> read(JsonObject values, Set<String> allowed) {
        if (values == null || values.entrySet().size() > 64) throw new IllegalArgumentException("Invalid client policy");
        Map<String, Boolean> result = new HashMap<>();
        for (String key : allowed) if (values.has(key)) {
            var value = values.get(key);
            if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) throw new IllegalArgumentException("Invalid policy decision");
            result.put(key, value.getAsBoolean());
        }
        return result;
    }
    public boolean module(String module, Rank rank) {
        return MODULES.contains(module) && (rank == Rank.OWNER || rank.isAdministrator() && permissions.getOrDefault(module, true));
    }
    public boolean feature(String feature) { return FEATURES.contains(feature) && features.getOrDefault(feature, true); }
}
