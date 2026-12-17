package org.badlion.anticheat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SignedStartProfileTest {
    @TempDir Path directory;

    @Test
    void acceptsOnlyTheSignedCurrentStartProfile() throws Exception {
        var keys = KeyPairGenerator.getInstance("Ed25519");
        var signer = keys.generateKeyPair();
        var stranger = keys.generateKeyPair();
        String hash = "ab".repeat(32);
        var expected = new IntegrityProtocol.Report("26.2", Map.of("minecraft", hash, "oneclient_unified", hash,
            "bac.launch-options", hash, "bac.native.lwjgl.dll", hash));
        var policy = new SignedStartProfile(expected, Set.of("11".repeat(32)), 20_000);
        var file = directory.resolve("approved.bac");
        byte[] signed = SignedStartProfile.sign(policy, signer.getPrivate());
        Files.write(file, signed);
        assertEquals(policy, SignedStartProfile.read(file, signer.getPublic(), 19_999));
        assertThrows(IOException.class, () -> SignedStartProfile.read(file, signer.getPublic(), 20_000));
        assertThrows(IOException.class, () -> SignedStartProfile.read(file, stranger.getPublic(), 19_999));

        signed[12] = signed[12] == 'A' ? (byte) 'B' : (byte) 'A';
        Files.write(file, signed);
        assertThrows(IOException.class, () -> SignedStartProfile.read(file, signer.getPublic(), 19_999));
    }

    @Test
    void acceptsBothPinnedKeysDuringRotationAndRejectsRetiredKeys() throws Exception {
        var keys = KeyPairGenerator.getInstance("Ed25519");
        var old = keys.generateKeyPair();
        var next = keys.generateKeyPair();
        String hash = "ab".repeat(32);
        var report = new IntegrityProtocol.Report("26.2",
            Map.of("minecraft", hash, "oneclient_unified", hash, "bac.launch-options", hash));
        var profile = new SignedStartProfile(report, Set.of(), 20_000);
        Path oldFile = Files.write(directory.resolve("old.bac"), SignedStartProfile.sign(profile, old.getPrivate()));
        Path nextFile = Files.write(directory.resolve("next.bac"), SignedStartProfile.sign(profile, next.getPrivate()));
        var overlap = List.of(next.getPublic(), old.getPublic());
        assertEquals(profile, SignedStartProfile.read(oldFile, overlap, 19_999));
        assertEquals(profile, SignedStartProfile.read(nextFile, overlap, 19_999));
        assertThrows(IOException.class, () -> SignedStartProfile.read(oldFile, List.of(next.getPublic()), 19_999));
    }

    @Test
    void requiresAnExactRuntimeMeasurementSetWhenAnyRuntimeKeyIsPresent() throws Exception {
        String hash = "ab".repeat(32);
        Map<String, String> hashes = new HashMap<>(Map.of("minecraft", hash, "oneclient_unified", hash,
            "bac.launch-options", hash, RuntimeEvidence.VERSION, hash));
        assertThrows(IllegalArgumentException.class, () ->
            new SignedStartProfile(new IntegrityProtocol.Report("26.2", hashes), Set.of(), 20_000));
        hashes.put(RuntimeEvidence.EXECUTABLE, hash);
        hashes.put(RuntimeEvidence.VM_LIBRARY, hash);
        hashes.put(RuntimeEvidence.MODULES, hash);
        var profile = new SignedStartProfile(new IntegrityProtocol.Report("26.2", hashes), Set.of(), 20_000);
        var signer = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        Path file = Files.write(directory.resolve("runtime.bac"), SignedStartProfile.sign(profile, signer.getPrivate()));
        assertEquals(profile, SignedStartProfile.read(file, signer.getPublic(), 19_999));
        hashes.put("bac.runtime.unrecognized", hash);
        assertThrows(IllegalArgumentException.class, () ->
            new SignedStartProfile(new IntegrityProtocol.Report("26.2", hashes), Set.of(), 20_000));
    }
}
