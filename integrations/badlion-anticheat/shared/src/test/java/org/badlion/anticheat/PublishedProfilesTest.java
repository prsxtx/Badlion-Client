package org.badlion.anticheat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import static org.junit.jupiter.api.Assertions.*;

class PublishedProfilesTest {
    @Test
    @EnabledIfSystemProperty(named = "bac.testProfiles", matches = ".+")
    void verifiesAllSevenSignedProfiles() throws Exception {
        var versions = new HashSet<String>();
        var keys = SignedStartProfile.releaseKeys();
        boolean requireRuntime = Boolean.getBoolean("bac.requireRuntimeProfiles");
        long now = Instant.now().toEpochMilli();
        try (var files = Files.list(Path.of(System.getProperty("bac.testProfiles")))) {
            for (Path file : files.filter(path -> path.getFileName().toString().endsWith(".bac")).toList()) {
                var profile = SignedStartProfile.read(file, keys, now);
                assertTrue(profile.expiresAt() > now, file.toString());
                assertTrue(versions.add(profile.installation().minecraft()), file.toString());
                if (requireRuntime) assertTrue(RuntimeEvidence.complete(profile.installation().fingerprints()), file.toString());
            }
        }
        assertEquals(Set.of("1.8.9", "1.21.1", "1.21.10", "1.21.11", "26.1.2", "26.2", "26.3"), versions);
    }
}
