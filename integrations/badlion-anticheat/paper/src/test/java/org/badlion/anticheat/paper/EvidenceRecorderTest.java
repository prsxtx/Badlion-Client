package org.badlion.anticheat.paper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EvidenceRecorderTest {
    @TempDir Path directory;
    @Test void capturesSubjectAndNearbySameWorldPlayersAndPreservesExistingCases() throws Exception {
        var plugin = plugin(); var server = plugin.getServer();
        World world = mock(World.class); when(world.getUID()).thenReturn(UUID.randomUUID());
        World other = mock(World.class); when(other.getUID()).thenReturn(UUID.randomUUID());
        Player subject = player("Subject", world, 0), near = player("Nearby", world, 12), far = player("FarAway", world, 100), elsewhere = player("OtherWorld", other, 0);
        doReturn(List.of(subject, near, far, elsewhere)).when(server).getOnlinePlayers();
        var saved = new java.util.concurrent.atomic.AtomicBoolean();
        var risk = new RiskEngine();
        var ownFinding = risk.observe(subject.getUniqueId(), RiskEngine.Check.BLOCK_BREAK_RATE, 91, 80, 30, 20, 1_000);
        var otherFinding = risk.observe(near.getUniqueId(), RiskEngine.Check.MELEE_DISTANCE, 7, 6, 30, 20, 1_000);
        try (var recorder = new EvidenceRecorder(plugin)) {
            assertFalse(recorder.save(subject, "../escape"));
            assertTrue(recorder.save(subject, "test-case", List.of(ownFinding, otherFinding), () -> saved.set(true)));
            assertFalse(recorder.save(subject, "test-case"));
        }
        String text = Files.readString(directory.resolve("replays/test-case.json"));
        assertTrue(saved.get());
        assertTrue(text.contains(ownFinding.id().toString()));
        assertFalse(text.contains(otherFinding.id().toString()));
        var checksum = java.security.MessageDigest.getInstance("SHA-256")
            .digest(Files.readAllBytes(directory.resolve("replays/test-case.json")));
        assertEquals(java.util.HexFormat.of().formatHex(checksum),
            Files.readString(directory.resolve("replays/test-case.json.sha256")).trim());
        assertTrue(text.contains("Subject") && text.contains("Nearby"));
        assertFalse(text.contains("FarAway") || text.contains("OtherWorld"));
        assertTrue(text.contains("server-observed-movement-and-events"));
        try (var recorder = new EvidenceRecorder(plugin)) { assertTrue(recorder.save(subject, "test-case")); }
        assertEquals(text, Files.readString(directory.resolve("replays/test-case.json")), "existing evidence must never be replaced");
        assertFalse(Files.exists(directory.resolve("replays/test-case.json.tmp")));
    }
    @Test void storageLimitRetainsOldEvidenceAndDoesNotSaveAnotherCase() throws Exception {
        var plugin = plugin(); var world = mock(World.class); when(world.getUID()).thenReturn(UUID.randomUUID());
        var subject = player("Subject", world, 0); var server = plugin.getServer(); doReturn(List.of(subject)).when(server).getOnlinePlayers();
        Files.createDirectories(directory.resolve("replays"));
        Path retained = directory.resolve("replays/retained.json");
        try (var file = new java.io.RandomAccessFile(retained.toFile(), "rw")) { file.setLength(32 * 1024 * 1024L); }
        var saved = new java.util.concurrent.atomic.AtomicBoolean();
        try (var recorder = new EvidenceRecorder(plugin)) {
            assertTrue(recorder.save(subject, "new-case", () -> saved.set(true)));
        }
        assertFalse(saved.get());
        assertEquals(32 * 1024 * 1024L, Files.size(retained));
        assertFalse(Files.exists(directory.resolve("replays/new-case.json")));
    }
    private JavaPlugin plugin() {
        var plugin = mock(JavaPlugin.class); var server = mock(Server.class, RETURNS_DEEP_STUBS);
        when(plugin.getServer()).thenReturn(server); when(plugin.getDataFolder()).thenReturn(directory.toFile());
        when(plugin.getLogger()).thenReturn(Logger.getLogger("replay-test"));
        var config = new YamlConfiguration(); config.set("replay.seconds", 60); config.set("replay.max-storage-mib", 32);
        when(plugin.getConfig()).thenReturn(config); return plugin;
    }
    private Player player(String name, World world, double x) {
        var player = mock(Player.class); when(player.getUniqueId()).thenReturn(UUID.randomUUID()); when(player.getName()).thenReturn(name);
        when(player.getWorld()).thenReturn(world); when(player.getHealth()).thenReturn(20d);
        when(player.getLocation()).thenReturn(new Location(world, x, 64, 0)); return player;
    }
}
