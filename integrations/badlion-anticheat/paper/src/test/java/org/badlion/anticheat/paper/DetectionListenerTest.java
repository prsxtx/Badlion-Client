package org.badlion.anticheat.paper;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DetectionListenerTest {
    private final AtomicLong clock = new AtomicLong();
    private final UUID account = UUID.randomUUID();
    private Player player;
    private World world;
    private Block ground;
    private Server server;
    private DetectionListener detection;

    @BeforeEach void setUp() {
        var plugin = mock(JavaPlugin.class);
        server = mock(Server.class);
        when(server.getTPS()).thenReturn(new double[] {20});
        when(plugin.getConfig()).thenReturn(new YamlConfiguration());
        when(plugin.getServer()).thenReturn(server);
        player = mock(Player.class);
        world = mock(World.class);
        ground = mock(Block.class);
        when(world.getBlockAt(any(Location.class))).thenReturn(ground);
        when(ground.getType()).thenReturn(Material.STONE);
        when(player.getLocation()).thenAnswer(ignored -> new Location(world, 0, 64, 0));
        when(player.getUniqueId()).thenReturn(account);
        when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
        when(player.getPing()).thenReturn(25);
        when(player.isOnGround()).thenReturn(true);
        detection = new DetectionListener(plugin, clock::get);
    }

    @Test void logsRepeatedExtraordinaryGroundDisplacementForReview() {
        move(0, 0, 1);
        move(250, 1, 3);
        move(500, 3, 5);
        assertTrue(detection.observations(account).isEmpty());
        move(1_000, 5, 16);
        var finding = detection.observations(account).getFirst();
        assertEquals(RiskEngine.Check.HORIZONTAL_DISPLACEMENT, finding.check());
        assertEquals(22, finding.measured());
        assertEquals(RiskEngine.Level.INFO, finding.level());
    }

    @Test void dropsSamplesDuringKnockbackIceAndLowTickRate() {
        move(0, 0, 1);
        detection.velocity(new PlayerVelocityEvent(player, new Vector(2, 0, 0)));
        move(500, 1, 25);
        move(1_000, 25, 50);
        when(ground.getType()).thenReturn(Material.ICE);
        move(2_500, 50, 80);
        when(ground.getType()).thenReturn(Material.STONE);
        move(3_000, 80, 115);
        when(server.getTPS()).thenReturn(new double[] {15});
        move(3_500, 115, 145);
        when(server.getTPS()).thenReturn(new double[] {20});
        move(4_000, 145, 147);
        assertTrue(detection.observations(account).isEmpty());
    }

    @Test void startsANewWindowAfterTeleportAndLeavingTheGround() {
        move(0, 0, 1);
        detection.teleport(new PlayerTeleportEvent(player, new Location(world, 1, 64, 0),
            new Location(world, 49, 64, 0), PlayerTeleportEvent.TeleportCause.PLUGIN));
        move(500, 49, 51);
        move(2_000, 51, 52);
        when(player.isOnGround()).thenReturn(false);
        move(2_200, 52, 65);
        when(player.isOnGround()).thenReturn(true);
        move(2_500, 65, 66);
        move(3_000, 66, 68);
        assertTrue(detection.observations(account).isEmpty());
    }

    @Test void doesNotAccumulateSuspiciousMovementDuringHighMsptEvenWhenTpsIsNormal() {
        when(server.getAverageTickTime()).thenReturn(60.0);
        move(0, 0, 1);
        move(500, 1, 20);
        move(1_000, 20, 45);
        when(server.getAverageTickTime()).thenReturn(5.0);
        move(1_500, 45, 46);
        move(2_000, 46, 48);
        assertTrue(detection.observations(account).isEmpty());
    }

    @Test void reportsOnlyDistantConfirmedPlacementSupport() {
        var support = mock(Block.class);
        var placed = mock(Block.class);
        var event = mock(BlockPlaceEvent.class);
        when(event.getPlayer()).thenReturn(player);
        when(event.getBlockAgainst()).thenReturn(support);
        when(event.getBlockPlaced()).thenReturn(placed);
        when(support.getWorld()).thenReturn(world);
        when(support.getY()).thenReturn(64);
        when(support.getFace(placed)).thenReturn(BlockFace.UP);
        when(player.getWorld()).thenReturn(world);
        when(player.getEyeLocation()).thenReturn(new Location(world, .5, 65.6, .5));
        detection.place(event);
        assertTrue(detection.observations(account).isEmpty());
        when(support.getX()).thenReturn(10);
        detection.place(event);
        var finding = detection.observations(account).getFirst();
        assertEquals(RiskEngine.Check.PLACEMENT_SUPPORT_DISTANCE, finding.check());
        assertEquals(RiskEngine.Level.INFO, finding.level());
    }

    private void move(long time, double from, double to) {
        clock.set(time);
        detection.move(new PlayerMoveEvent(player, new Location(world, from, 64, 0), new Location(world, to, 64, 0)));
    }
}
