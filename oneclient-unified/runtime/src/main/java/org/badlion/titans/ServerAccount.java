package org.badlion.titans;

import com.google.gson.JsonObject;
import java.util.UUID;

/** Current service authority uses a monotonic freshness bound and service time, never a persisted grant. */
public final class ServerAccount {
    private final UUID uuid;
    private final String name;
    private final Rank rank;
    private final Long rankExpiresAt, premiumExpiresAt;
    private final long serverTime, receivedNanos;
    private final int validSeconds;
    private final boolean premium;
    private final ClientPolicy policy;

    private ServerAccount(JsonObject value, UUID expected, String expectedName) {
        uuid = UUID.fromString(value.get("uuid").getAsString()); name = value.get("name").getAsString();
        if (!uuid.equals(expected) || !name.equalsIgnoreCase(expectedName)) throw new IllegalArgumentException("Account identity mismatch");
        rank = Rank.parse(value.get("rank").getAsString()); rankExpiresAt = expiry(value, "rankExpiresAt");
        serverTime = value.get("now").getAsBigDecimal().longValueExact();
        validSeconds = value.get("validForSeconds").getAsBigDecimal().intValueExact();
        if (serverTime < 0 || validSeconds < 1 || validSeconds > 30) throw new IllegalArgumentException("Invalid account freshness");
        JsonObject permissions = value.getAsJsonObject("premium");
        if (!permissions.get("eligible").getAsJsonPrimitive().isBoolean()) throw new IllegalArgumentException("Invalid premium authority");
        premium = permissions.get("eligible").getAsBoolean(); premiumExpiresAt = expiry(permissions, "expiresAt");
        policy = ClientPolicy.parse(value);
        receivedNanos = System.nanoTime();
    }
    static ServerAccount verified(JsonObject value, UUID expected, String name) { return new ServerAccount(value, expected, name); }
    private static Long expiry(JsonObject value, String key) {
        if (!value.has(key)) throw new IllegalArgumentException("Missing account expiry");
        if (value.get(key).isJsonNull()) return null;
        long result = value.get(key).getAsBigDecimal().longValueExact();
        if (result < 0) throw new IllegalArgumentException("Invalid account expiry");
        return result;
    }
    public UUID uuid() { return uuid; }
    public String name() { return name; }
    public Long rankExpiresAt() { return rankExpiresAt; }
    public Long premiumExpiresAt() { return premiumExpiresAt; }
    public long serverNow() { return serverTime + Math.min(Long.MAX_VALUE - serverTime, Math.max(0, (System.nanoTime() - receivedNanos) / 1_000_000)); }
    public boolean fresh() { return System.nanoTime() - receivedNanos < validSeconds * 1_000_000_000L; }
    public Rank rank() { return rankExpiresAt != null && rankExpiresAt <= serverNow() ? Rank.USER : rank; }
    public boolean moduleAllowed(String module) { return fresh() && policy.module(module, rank()); }
    public boolean featureAllowed(String feature) { return policy.feature(feature); }
    public boolean premiumConfirmed() { return fresh() && premium && (premiumExpiresAt == null || premiumExpiresAt > serverNow()); }
}
