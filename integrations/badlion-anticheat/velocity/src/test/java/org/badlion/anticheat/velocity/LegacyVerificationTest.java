package org.badlion.anticheat.velocity;

import com.velocitypowered.api.event.connection.LoginEvent;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.event.player.PlayerChooseInitialServerEvent;
import com.velocitypowered.api.event.player.ServerPostConnectEvent;
import com.velocitypowered.api.event.player.ServerPreConnectEvent;
import com.velocitypowered.api.event.permission.PermissionsSetupEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.network.ProtocolVersion;
import com.velocitypowered.api.proxy.ConnectionRequestBuilder;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.ServerConnection;
import com.velocitypowered.api.proxy.messages.ChannelIdentifier;
import com.velocitypowered.api.proxy.messages.LegacyChannelIdentifier;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import com.velocitypowered.api.proxy.server.ServerInfo;
import com.velocitypowered.api.permission.Tristate;
import net.kyori.adventure.text.Component;
import org.badlion.anticheat.BackendProtocol;
import org.badlion.anticheat.IntegrityProtocol;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.slf4j.Logger;

import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class LegacyVerificationTest {
    @TempDir Path directory;
    private static final ChannelIdentifier CHANNEL = new LegacyChannelIdentifier(IntegrityProtocol.LEGACY_PLAY);
    private static final String HASH = "ab".repeat(32);

    @Test
    void legacyAccountWaitsInVerificationLobbyUntilItReturnsTheCorrectReport() throws Exception {
        var fixture = fixture();
        var login = new LoginEvent(fixture.player);
        fixture.plugin.login(login);
        assertTrue(login.getResult().isAllowed());

        var initial = new PlayerChooseInitialServerEvent(fixture.player, fixture.game);
        fixture.plugin.chooseInitialServer(initial);
        assertEquals(fixture.waiting, initial.getInitialServer().orElseThrow());
        var earlyJoin = new ServerPreConnectEvent(fixture.player, fixture.game);
        fixture.plugin.serverPreConnect(earlyJoin);
        assertFalse(earlyJoin.getResult().isAllowed());

        byte[] nonce = start(fixture);
        fixture.plugin.pluginMessage(message(fixture, report(nonce, "1.8.9", HASH)));
        verify(fixture.request).connect();
        verify(fixture.player, never()).disconnect(any(Component.class));

        fixture.current.set(Optional.of(fixture.gameConnection));
        var allowed = new ServerPreConnectEvent(fixture.player, fixture.game);
        fixture.plugin.serverPreConnect(allowed);
        assertTrue(allowed.getResult().isAllowed());
        fixture.plugin.serverConnected(new ServerPostConnectEvent(fixture.player, fixture.waiting));
        verify(fixture.player).sendMessage(Component.text("Thanks for using Badlion Client!",
            net.kyori.adventure.text.format.NamedTextColor.GREEN,
            net.kyori.adventure.text.format.TextDecoration.BOLD));
    }

    @Test
    void alteredFilesDenyAccessAndRemainAvailableToAdministrators() throws Exception {
        var fixture = fixture();
        byte[] nonce = begin(fixture);
        fixture.plugin.pluginMessage(message(fixture, report(nonce, "1.8.9", "cd".repeat(32))));
        verify(fixture.request, never()).connect();
        verify(fixture.player).disconnect(any(Component.class));
        var cases = new Cases(directory.resolve("cases"));
        assertTrue(cases.read(fixture.player.getUniqueId()).getProperty("report").contains("Changed JAR minecraft"));
    }

    @Test
    void wrongVersionCannotEnterTheProtectedServer() throws Exception {
        var fixture = fixture();
        byte[] nonce = begin(fixture);
        fixture.plugin.pluginMessage(message(fixture, report(nonce, "1.21.1", HASH)));
        verify(fixture.player).disconnect(any(Component.class));
        verify(fixture.request, never()).connect();
    }

    @Test
    void reportFromAnEarlierChallengeCannotEnterTheProtectedServer() throws Exception {
        var fixture = fixture();
        begin(fixture);
        fixture.plugin.pluginMessage(message(fixture, report(IntegrityProtocol.challenge(), "1.8.9", HASH)));
        verify(fixture.player).disconnect(any(Component.class));
        verify(fixture.request, never()).connect();
    }

    @Test
    void bannedLegacyAccountIsRejectedBeforeBeingPlacedInTheLobby() throws Exception {
        var fixture = fixture();
        when(fixture.blocklist.blocked(fixture.player.getUniqueId())).thenReturn(true);
        var login = new LoginEvent(fixture.player);
        fixture.plugin.login(login);
        assertFalse(login.getResult().isAllowed());
        verify(fixture.player, never()).createConnectionRequest(any());
    }

    @Test
    void missingVerificationLobbyFailsTheLegacyLogin() throws Exception {
        var fixture = fixture();
        when(fixture.proxy.getServer("verification")).thenReturn(Optional.empty());
        var login = new LoginEvent(fixture.player);
        fixture.plugin.login(login);
        assertFalse(login.getResult().isAllowed());
    }

    @Test
    void configuredPermissionRequiresAValidSessionOnAProtectedServer() throws Exception {
        var fixture = fixture();
        var event = new PermissionsSetupEvent(fixture.player, subject -> permission -> Tristate.FALSE);
        fixture.plugin.permissions(event);
        var permissions = event.createFunction(fixture.player);
        assertEquals(Tristate.FALSE, permissions.getPermissionValue("grim.disabled"));
        byte[] nonce = begin(fixture);
        fixture.plugin.pluginMessage(message(fixture, report(nonce, "1.8.9", HASH)));
        assertEquals(Tristate.FALSE, permissions.getPermissionValue("grim.disabled"));
        fixture.current.set(Optional.of(fixture.gameConnection));
        assertEquals(Tristate.TRUE, permissions.getPermissionValue("grim.disabled"));
        assertEquals(Tristate.FALSE, permissions.getPermissionValue("unrelated.permission"));
        fixture.current.set(Optional.of(fixture.waitingConnection));
        assertEquals(Tristate.FALSE, permissions.getPermissionValue("grim.disabled"));
    }

    @Test
    void spigotBackendReceivesTheVerifiedGrantOnItsLegacyChannel() throws Exception {
        var fixture = fixture("backend-key=" + HASH + "\nlegacy-backend-servers=game\n");
        var channel = new LegacyChannelIdentifier(BackendProtocol.LEGACY_CHANNEL);
        var clientPacket = new PluginMessageEvent(fixture.player, fixture.gameConnection, channel, new byte[0]);
        fixture.plugin.pluginMessage(clientPacket);
        assertFalse(clientPacket.getResult().isAllowed());
        verify(fixture.gameConnection, never()).sendPluginMessage(any(ChannelIdentifier.class), any(byte[].class));

        byte[] nonce = begin(fixture);
        fixture.plugin.pluginMessage(message(fixture, report(nonce, "1.8.9", HASH)));
        fixture.current.set(Optional.of(fixture.gameConnection));
        fixture.plugin.serverConnected(new ServerPostConnectEvent(fixture.player, fixture.waiting));

        var packet = ArgumentCaptor.forClass(byte[].class);
        verify(fixture.gameConnection).sendPluginMessage(eq(channel), packet.capture());
        verify(fixture.gameConnection, never()).sendPluginMessage(eq(MinecraftChannelIdentifier.from(IntegrityProtocol.BACKEND)), any(byte[].class));
        byte[] key = java.util.HexFormat.of().parseHex(HASH);
        var grant = BackendProtocol.decode(key, fixture.player.getUniqueId(), System.currentTimeMillis(), packet.getValue());
        assertNotNull(grant);
        assertEquals("grim.disabled", grant.permission());
    }

    @Test
    void unchangedConfigUsesTheNamespacedBackendChannel() throws Exception {
        var fixture = fixture("backend-key=" + HASH + "\n");
        byte[] nonce = begin(fixture);
        fixture.plugin.pluginMessage(message(fixture, report(nonce, "1.8.9", HASH)));
        fixture.current.set(Optional.of(fixture.gameConnection));
        fixture.plugin.serverConnected(new ServerPostConnectEvent(fixture.player, fixture.waiting));
        verify(fixture.gameConnection).sendPluginMessage(eq(MinecraftChannelIdentifier.from(IntegrityProtocol.BACKEND)), any(byte[].class));
    }

    private byte[] begin(Fixture fixture) {
        fixture.plugin.chooseInitialServer(new PlayerChooseInitialServerEvent(fixture.player, fixture.game));
        return start(fixture);
    }

    private byte[] start(Fixture fixture) {
        fixture.current.set(Optional.of(fixture.waitingConnection));
        fixture.plugin.serverConnected(new ServerPostConnectEvent(fixture.player, null));
        var nonce = ArgumentCaptor.forClass(byte[].class);
        verify(fixture.player).sendPluginMessage(eq(CHANNEL), nonce.capture());
        assertEquals(IntegrityProtocol.NONCE_BYTES, nonce.getValue().length);
        return nonce.getValue();
    }

    private static byte[] report(byte[] nonce, String minecraft, String hash) throws Exception {
        return IntegrityProtocol.encode(nonce, new IntegrityProtocol.Report(minecraft,
            Map.of("minecraft", hash, "oneclient_unified", HASH)));
    }

    private static PluginMessageEvent message(Fixture fixture, byte[] report) {
        return new PluginMessageEvent(fixture.player, fixture.waitingConnection, CHANNEL, report);
    }

    private Fixture fixture() throws Exception {
        return fixture("");
    }

    private Fixture fixture(String extraConfig) throws Exception {
        Files.createDirectories(directory.resolve("profiles"));
        Files.writeString(directory.resolve("config.properties"),
            "enabled=true\nprotected-hosts=bac.test\nprotected-servers=game\nverification-server=verification\npermission=grim.disabled\n" + extraConfig);
        Files.writeString(directory.resolve("profiles/legacy.properties"),
            "minecraft=1.8.9\nfile.minecraft=" + HASH + "\nfile.oneclient_unified=" + HASH + "\n");
        var proxy = mock(ProxyServer.class, RETURNS_DEEP_STUBS);
        var waiting = server("verification", 30001);
        var game = server("game", 30002);
        when(proxy.getServer("verification")).thenReturn(Optional.of(waiting));
        var player = mock(Player.class);
        when(player.isOnlineMode()).thenReturn(true);
        when(player.isActive()).thenReturn(true);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getUsername()).thenReturn("LegacyTester");
        when(player.getVirtualHost()).thenReturn(Optional.of(InetSocketAddress.createUnresolved("bac.test", 25565)));
        when(player.getRemoteAddress()).thenReturn(new InetSocketAddress("127.0.0.1", 45678));
        when(player.getProtocolVersion()).thenReturn(ProtocolVersion.MINECRAFT_1_8);
        when(player.sendPluginMessage(any(ChannelIdentifier.class), any(byte[].class))).thenReturn(true);
        var current = new AtomicReference<Optional<ServerConnection>>(Optional.empty());
        when(player.getCurrentServer()).thenAnswer(invocation -> current.get());
        var waitingConnection = mock(ServerConnection.class);
        when(waitingConnection.getServer()).thenReturn(waiting);
        doReturn(waiting.getServerInfo()).when(waitingConnection).getServerInfo();
        var gameConnection = mock(ServerConnection.class);
        when(gameConnection.getServer()).thenReturn(game);
        doReturn(game.getServerInfo()).when(gameConnection).getServerInfo();
        var request = mock(ConnectionRequestBuilder.class);
        var result = mock(ConnectionRequestBuilder.Result.class);
        when(result.isSuccessful()).thenReturn(true);
        when(request.connect()).thenReturn(CompletableFuture.completedFuture(result));
        when(player.createConnectionRequest(game)).thenReturn(request);
        var blocklist = mock(BacBlocklist.class);
        when(blocklist.available()).thenReturn(true);
        when(blocklist.freshUntil()).thenReturn(Long.MAX_VALUE);
        var plugin = new BadlionAntiCheat(proxy, mock(Logger.class), directory, blocklist);
        plugin.initialize(mock(ProxyInitializeEvent.class));
        return new Fixture(plugin, proxy, player, waiting, game, waitingConnection, gameConnection, current, request, blocklist);
    }

    private static RegisteredServer server(String name, int port) {
        var server = mock(RegisteredServer.class);
        when(server.getServerInfo()).thenReturn(new ServerInfo(name, new InetSocketAddress("127.0.0.1", port)));
        return server;
    }

    private record Fixture(BadlionAntiCheat plugin, ProxyServer proxy, Player player, RegisteredServer waiting,
                           RegisteredServer game, ServerConnection waitingConnection, ServerConnection gameConnection,
                           AtomicReference<Optional<ServerConnection>> current, ConnectionRequestBuilder request, BacBlocklist blocklist) {}
}
