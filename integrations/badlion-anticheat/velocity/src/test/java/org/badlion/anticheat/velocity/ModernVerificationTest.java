package org.badlion.anticheat.velocity;

import com.velocitypowered.api.event.connection.LoginEvent;
import com.velocitypowered.api.event.connection.PreLoginEvent;
import com.velocitypowered.api.event.player.ServerPreConnectEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyPingEvent;
import com.velocitypowered.api.network.ProtocolVersion;
import com.velocitypowered.api.proxy.LoginPhaseConnection;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.messages.ChannelIdentifier;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import com.velocitypowered.api.proxy.server.ServerInfo;
import com.velocitypowered.api.proxy.server.ServerPing;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.badlion.anticheat.IntegrityProtocol;
import org.badlion.anticheat.ServerListProtocol;
import org.badlion.anticheat.SignedStartProfile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.slf4j.Logger;

import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ModernVerificationTest {
    private static final String HASH = "ab".repeat(32);
    private static final String MINECRAFT = "26.2";
    private static final InetSocketAddress PROTECTED = InetSocketAddress.createUnresolved("bac.test", 25565);
    private static final InetSocketAddress REMOTE = new InetSocketAddress("127.0.0.1", 45678);

    @TempDir Path directory;
    private BadlionAntiCheat plugin;
    private Player player;
    private RegisteredServer protectedBackend;

    @BeforeEach
    void startProxy() throws Exception {
        Files.createDirectory(directory.resolve("profiles"));
        Files.writeString(directory.resolve("config.properties"),
            "enabled=true\nprotected-hosts=bac.test\nprotected-servers=bac-game\n");
        Files.writeString(directory.resolve("profiles/approved.properties"),
            "minecraft=" + MINECRAFT + "\nfile.minecraft=" + HASH + "\nfile.oneclient_unified=" + HASH + "\n");
        var blocklist = mock(BacBlocklist.class);
        when(blocklist.available()).thenReturn(true);
        plugin = new BadlionAntiCheat(mock(ProxyServer.class, RETURNS_DEEP_STUBS), mock(Logger.class), directory, blocklist);
        plugin.initialize(mock(ProxyInitializeEvent.class));

        player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getUsername()).thenReturn("ModernTester");
        when(player.getProtocolVersion()).thenReturn(ProtocolVersion.MAXIMUM_VERSION);
        when(player.isOnlineMode()).thenReturn(true);
        when(player.getVirtualHost()).thenReturn(Optional.of(PROTECTED));
        when(player.getRemoteAddress()).thenReturn(REMOTE);
        when(player.getCurrentServer()).thenReturn(Optional.empty());
        protectedBackend = server("bac-game");
    }

    @ParameterizedTest
    @ValueSource(strings = {"bac.test", "BAC.TEST.", "lobby.test"})
    void protectedPingAdvertisesBadgeWithoutChangingDescriptionOrPlayerCount(String host) {
        when(player.getVirtualHost()).thenReturn(Optional.of(InetSocketAddress.createUnresolved(host, 25565)));
        var description = Component.text("Welcome", NamedTextColor.GREEN);
        var original = ServerPing.builder().version(new ServerPing.Version(47, "Minecraft"))
            .onlinePlayers(23).maximumPlayers(100).description(description).build();
        var ping = new ProxyPingEvent(player, original);

        plugin.advertiseServerListBadge(ping);

        if (host.equals("lobby.test")) {
            assertEquals(original, ping.getPing());
        } else {
            var advertisedDescription = ping.getPing().getDescriptionComponent();
            assertEquals(ServerListProtocol.BAC_STATUS, advertisedDescription.insertion());
            assertEquals(java.util.List.of(description), advertisedDescription.children());
            assertEquals(original.getPlayers(), ping.getPing().getPlayers());
            assertEquals(original.getVersion(), ping.getPing().getVersion());
            var markedPing = ping.getPing();
            plugin.advertiseServerListBadge(ping);
            assertEquals(markedPing, ping.getPing());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.21.1", "1.21.10", "1.21.11", "26.1.2", "26.2", "26.3"})
    void approvedProfileCanEnterProtectedBackendAfterLogin(String minecraft) throws Exception {
        Files.writeString(directory.resolve("profiles/approved.properties"),
            "minecraft=" + minecraft + "\nfile.minecraft=" + HASH + "\nfile.oneclient_unified=" + HASH + "\n");
        var blocklist = mock(BacBlocklist.class);
        when(blocklist.available()).thenReturn(true);
        plugin = new BadlionAntiCheat(mock(ProxyServer.class, RETURNS_DEEP_STUBS), mock(Logger.class), directory, blocklist);
        plugin.initialize(mock(ProxyInitializeEvent.class));
        sendReport(HASH, Map.of(), minecraft);
        var login = new LoginEvent(player);
        plugin.login(login);
        assertTrue(login.getResult().isAllowed());

        var connect = new ServerPreConnectEvent(player, protectedBackend);
        plugin.serverPreConnect(connect);
        assertTrue(connect.getResult().isAllowed());
    }

    @Test
    void unexpectedModFingerprintLeavesAReviewableCase() throws Exception {
        sendReport("cd".repeat(32));
        var login = new LoginEvent(player);
        plugin.login(login);
        assertFalse(login.getResult().isAllowed());
        var incident = new Cases(directory.resolve("cases")).read(player.getUniqueId());
        assertTrue(incident.getProperty("report").contains("Changed JAR oneclient_unified"));
        assertFalse(incident.containsKey("banned-until"));
    }

    @Test
    void firstLoginRecordsDllObservationWithoutDenyingAccess() throws Exception {
        String dllObservation = "ef".repeat(32);
        sendReport(HASH, Map.of(SignedStartProfile.NATIVE_OBSERVATION, dllObservation));

        var login = new LoginEvent(player);
        plugin.login(login);

        assertTrue(login.getResult().isAllowed());
        var incident = new Cases(directory.resolve("cases")).read(player.getUniqueId());
        assertEquals(dllObservation, incident.getProperty("runtime-digest"));
        assertFalse(incident.containsKey("banned-until"));
    }

    @Test
    void ordinaryLobbyStillAcceptsPlayersWithoutAnIntegritySession() {
        when(player.getVirtualHost()).thenReturn(Optional.of(InetSocketAddress.createUnresolved("public.test", 25565)));
        var login = new LoginEvent(player);
        plugin.login(login);
        assertTrue(login.getResult().isAllowed());

        var connect = new ServerPreConnectEvent(player, server("public-lobby"));
        plugin.serverPreConnect(connect);
        assertTrue(connect.getResult().isAllowed());
    }

    private void sendReport(String modHash) throws Exception {
        sendReport(modHash, Map.of());
    }

    private void sendReport(String modHash, Map<String, String> observations) throws Exception {
        sendReport(modHash, observations, MINECRAFT);
    }

    private void sendReport(String modHash, Map<String, String> observations, String minecraft) throws Exception {
        var connection = mock(LoginPhaseConnection.class);
        when(connection.getProtocolVersion()).thenReturn(ProtocolVersion.MAXIMUM_VERSION);
        when(connection.getVirtualHost()).thenReturn(Optional.of(PROTECTED));
        when(connection.getRemoteAddress()).thenReturn(REMOTE);
        when(connection.isActive()).thenReturn(true);

        plugin.preLogin(new PreLoginEvent(connection, player.getUsername()));
        var nonce = ArgumentCaptor.forClass(byte[].class);
        var reply = ArgumentCaptor.forClass(LoginPhaseConnection.MessageConsumer.class);
        verify(connection).sendLoginPluginMessage(any(ChannelIdentifier.class), nonce.capture(), reply.capture());
        var hashes = new HashMap<>(Map.of("minecraft", HASH, "oneclient_unified", modHash));
        hashes.putAll(observations);
        var report = new IntegrityProtocol.Report(minecraft, hashes);
        reply.getValue().onMessageResponse(IntegrityProtocol.encode(nonce.getValue(), report));
    }

    private static RegisteredServer server(String name) {
        var server = mock(RegisteredServer.class);
        when(server.getServerInfo()).thenReturn(new ServerInfo(name, new InetSocketAddress("127.0.0.1", 30001)));
        return server;
    }
}
