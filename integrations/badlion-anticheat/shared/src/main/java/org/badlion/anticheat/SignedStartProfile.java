package org.badlion.anticheat;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** Signed allowlist for a specific client installation. The draft exported by Minecraft has no authority. */
public record SignedStartProfile(IntegrityProtocol.Report installation, Set<String> approvedDlls, long expiresAt) {
    public static final String NATIVE_OBSERVATION = "bac.native-delta";
    private static final String KEY = "/META-INF/badlion/bac/release-public.txt";
    private static final byte[] DOMAIN = "Badlion/BAC/StartProfile/v1\n".getBytes(StandardCharsets.US_ASCII);
    private static final int MAX_BYTES = 96 * 1024;
    private static final long DAY_MS = 86_400_000;

    public SignedStartProfile {
        approvedDlls = Set.copyOf(approvedDlls);
        if (approvedDlls.size() > 512 || approvedDlls.stream().anyMatch(hash -> !hash.matches("[0-9a-f]{64}"))
                || !installation.fingerprints().containsKey("bac.launch-options")
                || (RuntimeEvidence.present(installation.fingerprints()) && !RuntimeEvidence.complete(installation.fingerprints()))
                || installation.fingerprints().containsKey(NATIVE_OBSERVATION)) {
            throw new IllegalArgumentException("Invalid BAC start profile entries");
        }
    }

    public static PublicKey releaseKey() throws IOException {
        return releaseKeys().get(0);
    }

    public static java.util.List<PublicKey> releaseKeys() throws IOException {
        try (var stream = SignedStartProfile.class.getResourceAsStream(KEY)) {
            if (stream == null) throw new IOException("BAC release public key is missing");
            byte[] data = stream.readNBytes(513);
            if (data.length > 512) throw new IOException("BAC release trust store exceeds its size limit");
            var entries = new String(data, StandardCharsets.US_ASCII).lines().map(String::strip)
                .filter(line -> !line.isEmpty()).distinct().toList();
            if (entries.isEmpty() || entries.size() > 5) throw new IOException("Invalid BAC release trust store size");
            var keys = new java.util.ArrayList<PublicKey>();
            for (String line : entries) keys.add(publicKey(line));
            return java.util.List.copyOf(keys);
        }
    }

    public static PublicKey publicKey(String base64) throws IOException {
        try {
            byte[] raw = Base64.getDecoder().decode(base64);
            byte[] header = HexFormat.of().parseHex("302a300506032b6570032100");
            if (raw.length != 32) throw new IOException("Invalid BAC release public key length");
            byte[] encoded = new byte[header.length + raw.length];
            System.arraycopy(header, 0, encoded, 0, header.length);
            System.arraycopy(raw, 0, encoded, header.length, raw.length);
            return KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(encoded));
        } catch (IllegalArgumentException | GeneralSecurityException invalid) {
            throw new IOException("Invalid BAC release public key", invalid);
        }
    }

    public static SignedStartProfile read(Path file, PublicKey key, long now) throws IOException {
        return read(file, java.util.List.of(key), now);
    }

    public static SignedStartProfile read(Path file, java.util.List<PublicKey> keys, long now) throws IOException {
        if (keys.isEmpty() || keys.size() > 5) throw new IOException("Invalid BAC profile trust store size");
        byte[] bytes = readBounded(file);
        String[] parts = new String(bytes, StandardCharsets.US_ASCII).strip().split("\n", -1);
        if (parts.length != 2) throw new IOException("Invalid signed BAC profile envelope");
        try {
            byte[] payload = Base64.getDecoder().decode(parts[0]);
            byte[] signature = Base64.getDecoder().decode(parts[1]);
            if (signature.length != 64) throw new IOException("Invalid BAC profile signature length");
            boolean verified = false;
            for (PublicKey key : keys) {
                Signature verifier = Signature.getInstance("Ed25519");
                verifier.initVerify(key);
                verifier.update(DOMAIN);
                verifier.update(payload);
                if (verifier.verify(signature)) {
                    verified = true;
                    break;
                }
            }
            if (!verified) throw new IOException("BAC start profile signature is invalid");
            Properties document = readProperties(payload);
            if (!"1".equals(document.getProperty("format"))) throw new IOException("Unsupported BAC start profile");
            long expires = Long.parseLong(document.getProperty("expires-at", "0"));
            if (expires <= now) throw new IOException("BAC start profile has expired");
            return fromProperties(document, expires);
        } catch (IllegalArgumentException | GeneralSecurityException invalid) {
            throw new IOException("Invalid BAC start profile", invalid);
        }
    }

    static SignedStartProfile fromProperties(Properties source, long expires) {
        var files = new TreeMap<String, String>();
        var dlls = new TreeSet<String>();
        for (String name : source.stringPropertyNames()) {
            if (name.startsWith("file.")) files.put(name.substring(5), source.getProperty(name));
            else if (name.startsWith("dll.") && "true".equals(source.getProperty(name))) dlls.add(name.substring(4));
            else if (!Set.of("minecraft", "format", "expires-at").contains(name)) throw new IllegalArgumentException("Unknown BAC start profile field: " + name);
        }
        return new SignedStartProfile(new IntegrityProtocol.Report(source.getProperty("minecraft", ""), files), dlls, expires);
    }

    static byte[] sign(SignedStartProfile profile, PrivateKey key) throws GeneralSecurityException {
        var lines = new StringBuilder("format=1\nminecraft=").append(profile.installation().minecraft())
            .append("\nexpires-at=").append(profile.expiresAt()).append('\n');
        new TreeMap<>(profile.installation().fingerprints()).forEach((name, hash) ->
            lines.append("file.").append(name).append('=').append(hash).append('\n'));
        new TreeSet<>(profile.approvedDlls()).forEach(hash -> lines.append("dll.").append(hash).append("=true\n"));
        byte[] data = lines.toString().getBytes(StandardCharsets.US_ASCII);
        Signature signer = Signature.getInstance("Ed25519");
        signer.initSign(key);
        signer.update(DOMAIN);
        signer.update(data);
        var base64 = Base64.getEncoder();
        return (base64.encodeToString(data) + '\n' + base64.encodeToString(signer.sign()) + '\n').getBytes(StandardCharsets.US_ASCII);
    }

    private static Properties readProperties(byte[] data) throws IOException {
        var properties = new Properties();
        properties.load(new ByteArrayInputStream(data));
        return properties;
    }

    private static byte[] readBounded(Path path) throws IOException {
        try (var stream = Files.newInputStream(path, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            byte[] bytes = stream.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) throw new IOException("BAC profile exceeds its size limit");
            return bytes;
        }
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 4) throw new IllegalArgumentException("Usage: SignedStartProfile <draft.properties> <release-private.pem> <valid-days> <output.bac>");
        int days = Integer.parseInt(args[2]);
        if (days < 1 || days > 365) throw new IllegalArgumentException("Validity must be from 1 to 365 days");
        var draft = readProperties(readBounded(Path.of(args[0])));
        var profile = fromProperties(draft, System.currentTimeMillis() + days * DAY_MS);
        String pem = new String(readBounded(Path.of(args[1])), StandardCharsets.US_ASCII);
        byte[] encoded = Base64.getDecoder().decode(pem.replace("-----BEGIN PRIVATE KEY-----", "")
            .replace("-----END PRIVATE KEY-----", "").replaceAll("\\s+", ""));
        var secret = KeyFactory.getInstance("Ed25519").generatePrivate(new PKCS8EncodedKeySpec(encoded));
        var output = Path.of(args[3]);
        if (!output.getFileName().toString().endsWith(".bac")) throw new IOException("Use a .bac profile filename");
        Path temporary = Files.createTempFile(output.toAbsolutePath().getParent(), "bac-profile-", ".tmp");
        try {
            Files.write(temporary, sign(profile, secret));
            read(temporary, releaseKeys(), System.currentTimeMillis());
            Files.move(temporary, output);
        } finally { Files.deleteIfExists(temporary); }
    }
}
