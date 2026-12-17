package org.badlion.anticheat;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Java 8-compatible session grants shared by Velocity, Paper and Spigot. */
public final class BackendProtocol {
    public static final String MODERN_CHANNEL = "badlion:integrity_backend";
    public static final String LEGACY_CHANNEL = "Badlion|Backend";
    private static final int MAC_LENGTH = 32;
    private static final Pattern PERMISSION = Pattern.compile("[a-z0-9][a-z0-9_.-]{1,95}");
    private static final Pattern REPLAY = Pattern.compile("badlion\\.replay\\.(saved\\.)?[a-f0-9]{32}-[0-9]{13}");

    private BackendProtocol() {}

    public static byte[] encode(byte[] key, UUID player, long expiresAt, String permission) {
        String value = player + "\n" + expiresAt + "\n" + permission;
        byte[] body = value.getBytes(StandardCharsets.US_ASCII);
        byte[] message = Arrays.copyOf(body, body.length + MAC_LENGTH);
        System.arraycopy(mac(key, body), 0, message, body.length, MAC_LENGTH);
        return message;
    }

    public static Grant decode(byte[] key, UUID player, long now, byte[] message) {
        if (key == null || key.length == 0 || message == null || message.length < 70 || message.length > 220) return null;
        int end = message.length - MAC_LENGTH;
        byte[] body = Arrays.copyOf(message, end);
        if (!MessageDigest.isEqual(mac(key, body), Arrays.copyOfRange(message, end, message.length))) return null;
        String[] fields = new String(body, StandardCharsets.US_ASCII).split("\n", -1);
        if (fields.length != 3 || !player.toString().equals(fields[0])) return null;
        try {
            long expiresAt = Long.parseLong(fields[1]);
            String permission = fields[2];
            if (expiresAt <= now || expiresAt > now + 120_000L) return null;
            if (!permission.isEmpty() && !validPermission(permission) && !REPLAY.matcher(permission).matches()) return null;
            return new Grant(expiresAt, permission);
        } catch (NumberFormatException invalid) {
            return null;
        }
    }

    public static boolean validPermission(String permission) {
        return PERMISSION.matcher(permission).matches() && !permission.startsWith("badlion.");
    }

    public static final class Grant {
        private final long expiresAt;
        private final String permission;

        private Grant(long expiresAt, String permission) {
            this.expiresAt = expiresAt;
            this.permission = permission;
        }

        public long expiresAt() { return expiresAt; }
        public String permission() { return permission; }
    }

    private static byte[] mac(byte[] key, byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(body);
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("HMAC-SHA256 is unavailable", failure);
        }
    }
}
