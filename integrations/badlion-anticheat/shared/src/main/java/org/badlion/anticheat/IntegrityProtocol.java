package org.badlion.anticheat;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

public final class IntegrityProtocol {
    public static final String NAMESPACE = "badlion";
    public static final String LOGIN = "integrity_login";
    public static final String PLAY = "integrity";
    public static final String LEGACY_PLAY = "Badlion|Check";
    public static final String BACKEND = BackendProtocol.MODERN_CHANNEL;
    public static final int MAX_REPORT_BYTES = 16_384;
    public static final int MAX_FILES = 240;
    public static final int NONCE_BYTES = 32;
    private static final int VERSION = 1;
    private static final SecureRandom RANDOM = new SecureRandom();

    private IntegrityProtocol() {}

    public record Report(String minecraft, Map<String, String> fingerprints) {
        public Report {
            if (!minecraft.matches("[a-zA-Z0-9_.+-]{1,32}")
                || fingerprints.isEmpty() || fingerprints.size() > MAX_FILES
                || !fingerprints.containsKey("minecraft") || !fingerprints.containsKey("oneclient_unified")) {
                throw new IllegalArgumentException("Incomplete Minecraft installation report");
            }
            for (var file : fingerprints.entrySet()) {
                if (!file.getKey().matches("[a-z0-9_.-]{1,72}") || !file.getValue().matches("[0-9a-f]{64}")) {
                    throw new IllegalArgumentException("Invalid file fingerprint");
                }
            }
            fingerprints = Map.copyOf(fingerprints);
        }
    }

    public static byte[] challenge() {
        byte[] result = new byte[NONCE_BYTES];
        RANDOM.nextBytes(result);
        return result;
    }

    public static byte[] encode(byte[] nonce, Report report) throws IOException {
        if (nonce.length != NONCE_BYTES) throw new IOException("Invalid challenge");
        var bytes = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(bytes)) {
            out.writeByte(VERSION);
            out.write(nonce);
            out.writeUTF(report.minecraft());
            out.writeShort(report.fingerprints().size());
            for (var file : new TreeMap<>(report.fingerprints()).entrySet()) {
                out.writeUTF(file.getKey());
                out.write(HexFormat.of().parseHex(file.getValue()));
            }
        }
        if (bytes.size() > MAX_REPORT_BYTES) throw new IOException("Integrity report is too large");
        return bytes.toByteArray();
    }

    public static Report decode(byte[] nonce, byte[] packet) throws IOException {
        if (nonce.length != NONCE_BYTES || packet == null || packet.length > MAX_REPORT_BYTES) {
            throw new IOException("Missing or oversized integrity report");
        }
        try (var in = new DataInputStream(new ByteArrayInputStream(packet))) {
            if (in.readUnsignedByte() != VERSION || !MessageDigest.isEqual(nonce, in.readNBytes(NONCE_BYTES))) {
                throw new IOException("Integrity report does not match challenge");
            }
            String minecraft = in.readUTF();
            int count = in.readUnsignedShort();
            if (count < 1 || count > MAX_FILES) throw new IOException("Invalid number of files");
            var files = new TreeMap<String, String>();
            for (int i = 0; i < count; i++) {
                String id = in.readUTF();
                byte[] hash = in.readNBytes(32);
                if (hash.length != 32 || files.putIfAbsent(id, HexFormat.of().formatHex(hash)) != null) {
                    throw new IOException("Missing or duplicate file fingerprint");
                }
            }
            if (in.read() != -1) throw new IOException("Trailing integrity data");
            return new Report(minecraft, files);
        } catch (IllegalArgumentException invalid) {
            throw new IOException("Invalid integrity report", invalid);
        }
    }

    public static byte[] backendGrant(byte[] key, UUID player, long expiresAt, String permission) {
        return BackendProtocol.encode(key, player, expiresAt, permission);
    }

    public static BackendGrant readBackendGrant(byte[] key, UUID player, long now, byte[] message) {
        BackendProtocol.Grant grant = BackendProtocol.decode(key, player, now, message);
        return grant == null ? null : new BackendGrant(grant.expiresAt(), grant.permission());
    }

    public static boolean validPermission(String permission) {
        return BackendProtocol.validPermission(permission);
    }

    public record BackendGrant(long expiresAt, String permission) {}

}
