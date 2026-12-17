package org.badlion.anticheat;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class IntegrityReplayTest {
    @Test void replayControlsAreSignedFreshAndPlayerBoundWithoutGrantingPermissions() {
        byte[] key = new byte[32]; key[0] = 37;
        UUID player = UUID.randomUUID(); long now = 1_800_000_000_000L;
        String control = "badlion.replay." + player.toString().replace("-", "") + "-" + now;
        byte[] packet = IntegrityProtocol.backendGrant(key, player, now + 30_000, control);
        assertEquals(control, IntegrityProtocol.readBackendGrant(key, player, now, packet).permission());
        assertFalse(IntegrityProtocol.validPermission(control));
        assertNull(IntegrityProtocol.readBackendGrant(key, UUID.randomUUID(), now, packet));
        assertNull(IntegrityProtocol.readBackendGrant(new byte[32], player, now, packet));
        assertNull(IntegrityProtocol.readBackendGrant(key, player, now + 30_000, packet));
        packet[10] ^= 1;
        assertNull(IntegrityProtocol.readBackendGrant(key, player, now, packet));
        for (String invalid : new String[]{"badlion.admin", "badlion.replay.../file", "badlion.replay." + "f".repeat(32) + "-1"}) {
            assertNull(IntegrityProtocol.readBackendGrant(key, player, now, IntegrityProtocol.backendGrant(key, player, now + 1000, invalid)));
        }
        assertEquals("example.verified", IntegrityProtocol.readBackendGrant(key, player, now,
            IntegrityProtocol.backendGrant(key, player, now + 1000, "example.verified")).permission());
    }
}
