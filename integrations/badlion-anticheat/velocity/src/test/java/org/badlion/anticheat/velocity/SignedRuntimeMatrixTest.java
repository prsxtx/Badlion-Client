package org.badlion.anticheat.velocity;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TreeMap;
import org.badlion.anticheat.IntegrityProtocol.Report;
import org.badlion.anticheat.RuntimeEvidence;
import org.badlion.anticheat.SignedStartProfile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import static org.junit.jupiter.api.Assertions.*;

class SignedRuntimeMatrixTest {
    @Test
    @EnabledIfSystemProperty(named = "bac.requireRuntimeProfiles", matches = "true")
    void proxyMatchesAllExactSignedRuntimeProfilesAndRejectsChangedModules() throws Exception {
        Path directory = Path.of(System.getProperty("bac.testProfiles"));
        var profiles = new Profiles(directory, true);
        var keys = SignedStartProfile.releaseKeys();
        int checked = 0;
        try (var files = Files.list(directory)) {
            for (Path file : files.filter(path -> path.getFileName().toString().endsWith(".bac")).toList()) {
                var installation = SignedStartProfile.read(file, keys, System.currentTimeMillis()).installation();
                var match = profiles.compare(installation);
                assertTrue(match.accepted(), file.toString());
                assertTrue(match.approval().hasRuntimeCoverage(), file.toString());
                var changed = new TreeMap<>(installation.fingerprints());
                changed.remove(RuntimeEvidence.MODULES);
                assertFalse(profiles.compare(new Report(installation.minecraft(), changed)).accepted(), file.toString());
                checked++;
            }
        }
        assertEquals(7, checked);
    }
}
