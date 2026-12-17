package org.badlion.anticheat.spigot;

import java.io.DataInputStream;
import java.util.Arrays;
import java.util.UUID;
import org.badlion.anticheat.BackendProtocol;
import org.bukkit.plugin.messaging.StandardMessenger;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BackendCompatibilityTest {
    @Test
    void pluginUsesTheLegacySpigotMessengerAndJava8Bytecode() throws Exception {
        StandardMessenger.validateChannel(BackendProtocol.LEGACY_CHANNEL);
        assertTrue(org.bukkit.plugin.messaging.Messenger.MAX_CHANNEL_SIZE >= BackendProtocol.LEGACY_CHANNEL.length());
        assertJava8(BadlionVerification.class);
        assertJava8(BackendProtocol.class);
    }

    @Test
    void rejectsExpiredChangedAndAccountMismatchedGrants() {
        UUID account = UUID.fromString("12345678-0000-4000-8000-0123456789ab");
        long now = 1_800_000_000_000L;
        byte[] key = new byte[32];
        Arrays.fill(key, (byte) 7);
        byte[] packet = BackendProtocol.encode(key, account, now + 30_000, "example.verified");
        BackendProtocol.Grant grant = BackendProtocol.decode(key, account, now, packet);
        assertNotNull(grant);
        assertEquals("example.verified", grant.permission());
        assertEquals(now + 30_000, grant.expiresAt());
        assertNull(BackendProtocol.decode(key, account, now + 30_000, packet));
        assertNull(BackendProtocol.decode(key, UUID.randomUUID(), now, packet));
        assertNull(BackendProtocol.decode(new byte[32], account, now, packet));
        packet[packet.length - 1] ^= 1;
        assertNull(BackendProtocol.decode(key, account, now, packet));
    }

    private static void assertJava8(Class<?> type) throws Exception {
        try (DataInputStream bytes = new DataInputStream(type.getResourceAsStream(type.getSimpleName() + ".class"))) {
            assertEquals(0xCAFEBABE, bytes.readInt());
            bytes.readUnsignedShort();
            assertEquals(52, bytes.readUnsignedShort());
        }
    }
}
