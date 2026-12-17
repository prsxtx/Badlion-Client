package org.badlion.anticheat.velocity;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import org.badlion.anticheat.IntegrityProtocol.Report;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class TrustLevelTest {
    @TempDir Path directory;

    @Test void onlyCurrentMatchingProfilesPermitProtectedBackends() throws Exception {
        String hash = "ab".repeat(32);
        Files.writeString(directory.resolve("approved.properties"),
            "minecraft=1.8.9\nfile.minecraft=" + hash + "\nfile.oneclient_unified=" + hash + "\n");
        var report = new Report("1.8.9", Map.of("minecraft", hash, "oneclient_unified", hash));
        var profiles = new Profiles(directory, false, Set.of());
        var match = profiles.compare(report);
        assertTrue(match.accepted());
        assertFalse(match.approval().signed());
        assertTrue(profiles.stillApproves(match.approval()));
        assertFalse(new Profiles(directory, false, Set.of("approved.properties")).stillApproves(match.approval()));
        assertFalse(new Profiles(directory, true).compare(report).accepted());
    }

    @Test void signingIsRequiredForEnhancedTrustAndAdvisoriesDoNotElevateTrust() {
        assertTrue(TrustLevel.from(true, false, true, false, true, true, true).admits(true));
        assertFalse(TrustLevel.from(true, false, true, false, true, true, false).admits(true));
        assertEquals(TrustLevel.DEGRADED, TrustLevel.from(true, false, false, false, true, true, true));
        assertEquals(TrustLevel.EXPIRED, TrustLevel.from(true, false, true, false, true, false, true));
        assertEquals(TrustLevel.REJECTED, TrustLevel.from(true, true, true, false, true, true, true));
        assertEquals(TrustLevel.VERIFYING, TrustLevel.from(true, false, true, true, false, false, false));
        assertEquals(TrustLevel.UNVERIFIED, TrustLevel.from(true, false, true, false, false, false, false));
    }

    @Test void withdrawingClientDigestAppliesToAllProfileNamesAndExistingApprovals() throws Exception {
        String minecraft = "aa".repeat(32);
        String badClient = "bb".repeat(32);
        String rollback = "cc".repeat(32);
        for (String id : Set.of("first", "alias", "rollback")) {
            String client = id.equals("rollback") ? rollback : badClient;
            Files.writeString(directory.resolve(id + ".properties"),
                "minecraft=26.2\nfile.minecraft=" + minecraft + "\nfile.oneclient_unified=" + client + "\n");
        }
        var oldReport = new Report("26.2", Map.of("minecraft", minecraft, "oneclient_unified", badClient));
        var priorApproval = new Profiles(directory, false).compare(oldReport).approval();
        var profiles = new Profiles(directory, false, Set.of(), Set.of(badClient));
        assertNotNull(priorApproval);
        assertFalse(profiles.stillApproves(priorApproval));
        assertEquals("Client release withdrawn", profiles.compare(oldReport).profile());
        assertTrue(profiles.compare(new Report("26.2", Map.of("minecraft", minecraft, "oneclient_unified", rollback))).accepted());
    }
}
