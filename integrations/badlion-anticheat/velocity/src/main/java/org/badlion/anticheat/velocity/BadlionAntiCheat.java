package org.badlion.anticheat.velocity;

import com.google.inject.Inject;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.connection.LoginEvent;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.event.connection.PreLoginEvent;
import com.velocitypowered.api.event.permission.PermissionsSetupEvent;
import com.velocitypowered.api.event.player.PlayerChooseInitialServerEvent;
import com.velocitypowered.api.event.player.ServerPostConnectEvent;
import com.velocitypowered.api.event.player.ServerPreConnectEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyPingEvent;
import com.velocitypowered.api.permission.Tristate;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.InboundConnection;
import com.velocitypowered.api.proxy.LoginPhaseConnection;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.ServerConnection;
import com.velocitypowered.api.proxy.messages.ChannelIdentifier;
import com.velocitypowered.api.proxy.messages.LegacyChannelIdentifier;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.badlion.anticheat.BackendProtocol;
import org.badlion.anticheat.IntegrityProtocol;
import org.badlion.anticheat.ServerListProtocol;
import org.badlion.anticheat.SignedStartProfile;
import org.slf4j.Logger;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Plugin(id = "badlion-anticheat", name = "Badlion Anti-Cheat", version = "0.4.0-rc.2")
public final class BadlionAntiCheat {
    private static final String ADMIN = "badlion.anticheat.admin";
    private static final MinecraftChannelIdentifier LOGIN = MinecraftChannelIdentifier.create(
        IntegrityProtocol.NAMESPACE, IntegrityProtocol.LOGIN);
    private static final MinecraftChannelIdentifier PLAY = MinecraftChannelIdentifier.create(
        IntegrityProtocol.NAMESPACE, IntegrityProtocol.PLAY);
    private static final LegacyChannelIdentifier LEGACY_PLAY = new LegacyChannelIdentifier(IntegrityProtocol.LEGACY_PLAY);
    private static final MinecraftChannelIdentifier BACKEND = MinecraftChannelIdentifier.from(IntegrityProtocol.BACKEND);
    private static final LegacyChannelIdentifier LEGACY_BACKEND = new LegacyChannelIdentifier(BackendProtocol.LEGACY_CHANNEL);
    private static final Component REQUIRED = error("Enable Badlion Anti-Cheat and join using an approved Badlion Client installation.");
    private static final Component FAILED = error("Badlion Anti-Cheat could not verify this installation. Update your client and reconnect.");
    private static final Component UNAVAILABLE = error("Badlion Anti-Cheat is temporarily unavailable.");
    private static final Component THANKS = Component.text("Thanks for using Badlion Client!", NamedTextColor.GREEN, TextDecoration.BOLD);
    private static final Component ENABLING = Component.text("Enabling Badlion Anti-Cheat…");
    private static final Component TIMEOUT = error("Badlion Anti-Cheat timed out. Please reconnect.");
    private static final long LOGIN_TIMEOUT_MS = 60_000;
    private static final long RESPONSE_MS = VerificationSession.RESPONSE_MS;

    private final ProxyServer proxy;
    private final Logger logger;
    private final Path data;
    private final ConcurrentHashMap<LoginKey, Pending> pending = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Player, VerificationSession> sessions = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Player, LegacyCheck> legacyChecks = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Player, ReplayKick> replayKicks = new ConcurrentHashMap<>();
    private record ReplayKick(String caseId) {}
    private final BacBlocklist blocklist;
    private volatile Settings settings;
    private volatile Profiles profiles;
    private Cases cases;

    @Inject
    public BadlionAntiCheat(ProxyServer proxy, Logger logger, @DataDirectory Path data) {
        this(proxy, logger, data, new BacBlocklist());
    }

    BadlionAntiCheat(ProxyServer proxy, Logger logger, Path data, BacBlocklist blocklist) {
        this.proxy = proxy;
        this.logger = logger;
        this.data = data;
        this.blocklist = blocklist;
    }

    @Subscribe
    public void initialize(ProxyInitializeEvent event) {
        try {
            Files.createDirectories(data);
            Path config = data.resolve("config.properties");
            if (Files.notExists(config)) {
                try (var sample = BadlionAntiCheat.class.getResourceAsStream("/config.properties")) {
                    Files.copy(sample, config);
                }
            }
            Settings loaded = Settings.load(config);
            profiles = new Profiles(data.resolve("profiles"), loaded.signedProfiles, loaded.revokedProfiles, loaded.revokedClients);
            cases = new Cases(data.resolve("cases"));
            proxy.getChannelRegistrar().register(PLAY, LEGACY_PLAY, BACKEND, LEGACY_BACKEND);
            var meta = proxy.getCommandManager().metaBuilder("bac").plugin(this).build();
            proxy.getCommandManager().register(meta, new Moderation());
            proxy.getScheduler().buildTask(this, this::recheck).repeat(Duration.ofSeconds(2)).schedule();
            settings = loaded;
            if (loaded.enabled) blocklist.refresh(loaded.blocklist);
        } catch (IOException | RuntimeException problem) {
            logger.error("Could not initialize Badlion Anti-Cheat. The proxy will reject logins until configuration is repaired.", problem);
        }
    }

    @Subscribe
    public void preLogin(PreLoginEvent event) {
        Settings config = settings;
        InboundConnection inbound = event.getConnection();
        if (config == null || !config.enabled || !event.getResult().isAllowed()
            || !config.hosts.contains(host(inbound))) return;
        event.setResult(PreLoginEvent.PreLoginComponentResult.forceOnlineMode());
        if (!(inbound instanceof LoginPhaseConnection login)
            || inbound.getProtocolVersion().getProtocol() < 393) return;
        var key = loginKey(inbound, event.getUsername());
        pending.remove(key);
        byte[] nonce = IntegrityProtocol.challenge();
        login.sendLoginPluginMessage(LOGIN, nonce, payload -> {
            if (!inbound.isActive()) return;
            Profiles.Match match = null;
            String nativeObservation = null;
            if (payload != null && payload.length > 0) {
                try {
                    var report = IntegrityProtocol.decode(nonce, payload);
                    nativeObservation = report.fingerprints().get(SignedStartProfile.NATIVE_OBSERVATION);
                    match = profiles.compare(report);
                } catch (IOException invalid) {
                    match = new Profiles.Match("Invalid report", List.of("Malformed login response"));
                }
            }
            if (match != null) pending.put(key, new Pending(match, nativeObservation, System.currentTimeMillis() + LOGIN_TIMEOUT_MS));
        });
    }

    @Subscribe(priority = Short.MIN_VALUE)
    public void advertiseServerListBadge(ProxyPingEvent event) {
        Settings config = settings;
        if (config == null || !config.enabled || !event.getResult().isAllowed()
            || !config.hosts.contains(host(event.getConnection()))) return;

        var ping = event.getPing();
        var description = ping.getDescriptionComponent();
        if (ServerListProtocol.BAC_STATUS.equals(description.insertion())) return;
        // The root has no visible text. Clients without BAC can still render the original MOTD.
        event.setPing(ping.asBuilder()
            .description(Component.text().insertion(ServerListProtocol.BAC_STATUS).append(description).build())
            .build());
    }

    @Subscribe(priority = Short.MIN_VALUE)
    public void login(LoginEvent event) {
        if (!event.getResult().isAllowed()) return;
        Settings config = settings;
        Player player = event.getPlayer();
        if (config == null) {
            event.setResult(LoginEvent.ComponentResult.denied(UNAVAILABLE));
            return;
        }
        if (!config.enabled || !config.hosts.contains(host(player))) return;
        Pending report = pending.remove(loginKey(player, player.getUsername()));
        try {
            Component denial = blocklistDenial(player);
            if (denial != null) {
                event.setResult(LoginEvent.ComponentResult.denied(denial));
                return;
            }
            if (!player.isOnlineMode()) {
                event.setResult(LoginEvent.ComponentResult.denied(REQUIRED));
                return;
            }
            if (legacy(player)) {
                if (verificationServer(config).isEmpty()) event.setResult(LoginEvent.ComponentResult.denied(UNAVAILABLE));
                return;
            }
            if (report == null || report.expiresAt < System.currentTimeMillis()) {
                event.setResult(LoginEvent.ComponentResult.denied(REQUIRED));
                return;
            }
            if (report.nativeObservation != null) cases.observeNative(player.getUniqueId(), player.getUsername(), report.nativeObservation);
            if (!report.match.accepted()) {
                flag(player, report.match);
                event.setResult(LoginEvent.ComponentResult.denied(FAILED));
                return;
            }
            long now = System.currentTimeMillis();
            if (report.match.expiresAt() <= now || !profiles.stillApproves(report.match.approval())) {
                event.setResult(LoginEvent.ComponentResult.denied(FAILED));
                return;
            }
            sessions.put(player, new VerificationSession(now, report.match.approval()));
        } catch (IOException | RuntimeException problem) {
            logger.error("Could not verify integrity login for {}", player.getUniqueId(), problem);
            event.setResult(LoginEvent.ComponentResult.denied(UNAVAILABLE));
        }
    }

    @Subscribe(priority = Short.MIN_VALUE)
    public void chooseInitialServer(PlayerChooseInitialServerEvent event) {
        Settings config = settings;
        Player player = event.getPlayer();
        if (config == null || !config.enabled || !legacy(player) || !config.hosts.contains(host(player))) return;
        var destination = event.getInitialServer().filter(server -> config.backends.contains(server.getServerInfo().getName()));
        var verification = verificationServer(config);
        if (destination.isEmpty() || verification.isEmpty() || !player.isOnlineMode()) {
            event.setInitialServer(null);
            player.disconnect(UNAVAILABLE);
            return;
        }
        legacyChecks.put(player, new LegacyCheck(destination.get(), null, System.currentTimeMillis() + LOGIN_TIMEOUT_MS));
        event.setInitialServer(verification.get());
    }

    @Subscribe(priority = Short.MIN_VALUE)
    public void serverPreConnect(ServerPreConnectEvent event) {
        Settings config = settings;
        if (config == null || !config.enabled) return;
        var target = event.getResult().getServer();
        if (target.isEmpty()) return;
        Player player = event.getPlayer();
        String destination = target.get().getServerInfo().getName();
        boolean waiting = legacyChecks.containsKey(player);
        boolean verification = destination.equals(config.verificationServer);
        if (waiting || verification) {
            if (waiting && verification) return;
            event.setResult(ServerPreConnectEvent.ServerResult.denied());
            return;
        }
        if (!config.backends.contains(destination)) return;
        Component rejection = blocklistDenial(player);
        if (rejection == null && admits(player, destination, config)) return;
        if (rejection == null) rejection = REQUIRED;
        event.setResult(ServerPreConnectEvent.ServerResult.denied());
        if (player.getCurrentServer().isEmpty()) player.disconnect(rejection);
        else player.sendMessage(rejection);
    }

    @Subscribe
    public void serverConnected(ServerPostConnectEvent event) {
        Player player = event.getPlayer();
        Settings config = settings;
        if (config != null && config.enabled && onServer(player, config.verificationServer)) {
            startLegacyCheck(player);
            return;
        }
        if (!onProtectedServer(player)) return;
        VerificationSession session = sessions.get(player);
        if (session == null || !verified(player)) {
            player.disconnect(REQUIRED);
            return;
        }
        if (session.announce()) player.sendMessage(THANKS);
        pushBackend(player);
    }

    @Subscribe(priority = Short.MIN_VALUE)
    public void permissions(PermissionsSetupEvent event) {
        if (!(event.getSubject() instanceof Player player)) return;
        var original = event.getProvider();
        event.setProvider(subject -> {
            var existing = original.createFunction(subject);
            return permission -> permission.equals(sessionPermission(player)) && !permission.isEmpty()
                ? Tristate.TRUE : existing.getPermissionValue(permission);
        });
    }

    @Subscribe
    public void pluginMessage(PluginMessageEvent event) {
        var channel = event.getIdentifier();
        if (!BACKEND.equals(channel) && !LEGACY_BACKEND.equals(channel) && !PLAY.equals(channel) && !LEGACY_PLAY.equals(channel)) return;
        event.setResult(PluginMessageEvent.ForwardResult.handled());
        if (LEGACY_BACKEND.equals(channel)) return;
        if (BACKEND.equals(channel) && event.getSource() instanceof ServerConnection backend
            && event.getTarget() instanceof Player target) {
            ReplayKick request = replayKicks.get(target);
            Settings config = settings;
            if (request != null && config != null && config.backends.contains(backend.getServerInfo().getName())
                && target.getCurrentServer().filter(current -> current == backend).isPresent()) {
                var response = IntegrityProtocol.readBackendGrant(config.backendKey, target.getUniqueId(), System.currentTimeMillis(), event.getData());
                if (response != null && response.permission().equals("badlion.replay.saved." + request.caseId())
                    && replayKicks.remove(target, request)) {
                    try {
                        cases.replaySaved(target.getUniqueId(), request.caseId());
                    } catch (IOException failure) {
                        logger.warn("Could not record completed BAC replay {}", request.caseId(), failure);
                    }
                    target.disconnect(banMessage());
                }
            }
            return;
        }
        if (!(event.getSource() instanceof Player player) || !playChannel(player).equals(channel)) return;
        var check = legacyChecks.get(player);
        if (check != null) {
            finishLegacyCheck(player, check, event.getData());
            return;
        }
        if (!onProtectedServer(player)) return;
        VerificationSession session = sessions.get(player);
        if (session == null) return;
        byte[] nonce = session.takeChallenge(System.currentTimeMillis());
        if (nonce == null) return;
        try {
            var match = compare(player, nonce, event.getData());
            if (!match.accepted()) {
                flag(player, match);
                disconnect(player, FAILED);
                return;
            }
            if (sessions.get(player) != session) return;
            if (!profiles.stillApproves(match.approval()) || !session.renew(System.currentTimeMillis(), match.approval())) {
                disconnect(player, TIMEOUT);
                return;
            }
            if (!verified(player)) {
                disconnect(player, FAILED);
                return;
            }
            pushBackend(player);
        } catch (IOException | RuntimeException invalid) {
            disconnect(player, FAILED);
        }
    }

    @Subscribe
    public void disconnect(DisconnectEvent event) {
        replayKicks.remove(event.getPlayer());
        sessions.remove(event.getPlayer());
        legacyChecks.remove(event.getPlayer());
    }

    private void startLegacyCheck(Player player) {
        var check = legacyChecks.get(player);
        if (check == null) {
            disconnect(player, REQUIRED);
            return;
        }
        if (check.nonce != null) return;
        var armed = new LegacyCheck(check.destination, IntegrityProtocol.challenge(), System.currentTimeMillis() + RESPONSE_MS);
        if (!legacyChecks.replace(player, check, armed)) return;
        player.showTitle(Title.title(ENABLING, Component.empty(), Title.Times.times(Duration.ZERO, Duration.ofSeconds(15), Duration.ZERO)));
        if (!player.sendPluginMessage(LEGACY_PLAY, armed.nonce)) disconnect(player, UNAVAILABLE);
    }

    private void finishLegacyCheck(Player player, LegacyCheck check, byte[] payload) {
        Settings config = settings;
        if (!onServer(player, config.verificationServer) || check.nonce == null
            || check.expiresAt <= System.currentTimeMillis() || !legacyChecks.remove(player, check)) return;
        try {
            Component denial = blocklistDenial(player);
            if (denial != null) {
                disconnect(player, denial);
                return;
            }
            var match = compare(player, check.nonce, payload);
            if (!match.accepted()) {
                flag(player, match);
                disconnect(player, FAILED);
                return;
            }
            long now = System.currentTimeMillis();
            if (match.expiresAt() <= now || check.expiresAt <= now || !profiles.stillApproves(match.approval())) {
                disconnect(player, TIMEOUT);
                return;
            }
            if (!player.isActive()) return;
            sessions.put(player, new VerificationSession(now, match.approval()));
            if (!player.isActive()) {
                sessions.remove(player);
                return;
            }
            player.clearTitle();
            player.createConnectionRequest(check.destination).connect().whenComplete((result, failure) -> {
                if (failure != null || !result.isSuccessful()) disconnect(player, UNAVAILABLE);
            });
        } catch (IOException | RuntimeException problem) {
            disconnect(player, FAILED);
        }
    }

    private Profiles.Match compare(Player player, byte[] nonce, byte[] payload) throws IOException {
        var report = IntegrityProtocol.decode(nonce, payload);
        if (legacy(player) && !"1.8.9".equals(report.minecraft())) throw new IOException("Expected a Minecraft 1.8.9 report");
        String observation = report.fingerprints().get(SignedStartProfile.NATIVE_OBSERVATION);
        if (observation != null) {
            cases.observeNative(player.getUniqueId(), player.getUsername(), observation);
        }
        return profiles.compare(report);
    }

    private static boolean legacy(Player player) {
        return player.getProtocolVersion().getProtocol() == 47;
    }

    private static ChannelIdentifier playChannel(Player player) {
        return legacy(player) ? LEGACY_PLAY : PLAY;
    }

    private Optional<RegisteredServer> verificationServer(Settings config) {
        return config.verificationServer.isEmpty() ? Optional.empty() : proxy.getServer(config.verificationServer);
    }

    private static boolean onServer(Player player, String name) {
        return player.getCurrentServer().map(server -> server.getServerInfo().getName().equals(name)).orElse(false);
    }

    private void recheck() {
        long now = System.currentTimeMillis();
        Settings config = settings;
        if (config != null && config.enabled) blocklist.refresh(config.blocklist);
        pending.values().removeIf(report -> report.expiresAt < now);
        legacyChecks.forEach((player, check) -> {
            if (check.expiresAt < now && legacyChecks.remove(player, check)) disconnect(player, TIMEOUT);
        });
        sessions.forEach((player, session) -> {
            if (!onProtectedServer(player)) {
                if (!session.valid(now) || !profiles.stillApproves(session.approval())) sessions.remove(player, session);
                return;
            }
            if (blocklist.blocked(player.getUniqueId())) {
                if (sessions.remove(player, session)) captureAndKick(player);
                return;
            }
            if (!blocklist.available()) {
                disconnect(player, UNAVAILABLE);
                return;
            }
            if (!session.valid(now)) {
                if (sessions.remove(player, session)) player.disconnect(TIMEOUT);
                return;
            }
            if (!verified(player)) {
                if (sessions.remove(player, session)) player.disconnect(FAILED);
                return;
            }
            byte[] nonce = session.nextChallenge(now);
            if (nonce != null) player.sendPluginMessage(playChannel(player), nonce);
        });
    }

    private void disconnect(Player player, Component reason) {
        sessions.remove(player);
        legacyChecks.remove(player);
        player.disconnect(reason);
    }

    private boolean onProtectedServer(Player player) {
        Settings config = settings;
        return config != null && config.enabled && player.getCurrentServer()
            .map(server -> config.backends.contains(server.getServerInfo().getName())).orElse(false);
    }

    private boolean verified(Player player) {
        Settings config = settings;
        return config != null && admits(player, player.getCurrentServer()
            .map(server -> server.getServerInfo().getName()).orElse(""), config);
    }

    private boolean admits(Player player, String backend, Settings config) {
        VerificationSession session = sessions.get(player);
        Profiles.Profile approval = session == null ? null : session.approval();
        return trust(player).admits(config.enhancedBackends.contains(backend) || config.runtimeBackends.contains(backend))
            && (!config.runtimeBackends.contains(backend) || (approval != null && approval.hasRuntimeCoverage()));
    }

    private TrustLevel trust(Player player) {
        VerificationSession session = sessions.get(player);
        Profiles.Profile approval = session == null ? null : session.approval();
        return TrustLevel.from(player.isOnlineMode(), blocklist.blocked(player.getUniqueId()), blocklist.available(),
            legacyChecks.containsKey(player), session != null,
            session != null && session.valid(System.currentTimeMillis()) && profiles.stillApproves(approval),
            approval != null && approval.signed());
    }

    private String sessionPermission(Player player) {
        Settings config = settings;
        return config != null && onProtectedServer(player) && verified(player)
            && (config.permissionPlayers.isEmpty() || config.permissionPlayers.contains(player.getUniqueId()))
            ? config.permission : "";
    }

    private void pushBackend(Player player) {
        Settings config = settings;
        VerificationSession session = sessions.get(player);
        if (config == null || config.backendKey.length == 0 || session == null || !verified(player)) return;
        var backend = player.getCurrentServer().orElse(null);
        if (backend == null) return;
        String name = backend.getServerInfo().getName();
        if (!config.backends.contains(name)) return;
        long expiresAt = Math.min(session.expiresAt(), blocklist.freshUntil());
        if (expiresAt <= System.currentTimeMillis() || sessions.get(player) != session) return;
        byte[] grant = IntegrityProtocol.backendGrant(config.backendKey, player.getUniqueId(),
            expiresAt, sessionPermission(player));
        backend.sendPluginMessage(config.legacyBackends.contains(name) ? LEGACY_BACKEND : BACKEND, grant);
    }

    private void flag(Player player, Profiles.Match match) throws IOException {
        cases.flag(player.getUniqueId(), player.getUsername(), match.profile() + "\n" + String.join("\n", match.differences()));
        logger.warn("Integrity mismatch for {}. Review it with /bac info {}.", player.getUsername(), player.getUniqueId());
    }

    private Component blocklistDenial(Player player) {
        if (blocklist.blocked(player.getUniqueId())) return banMessage();
        return blocklist.available() ? null : UNAVAILABLE;
    }

    private void captureAndKick(Player player) {
        Settings config = settings;
        var backend = player.getCurrentServer();
        if (config == null || config.backendKey.length == 0 || backend.isEmpty()
                || !config.backends.contains(backend.get().getServerInfo().getName())
                || config.legacyBackends.contains(backend.get().getServerInfo().getName())) {
            disconnect(player, banMessage());
            return;
        }
        UUID account = player.getUniqueId();
        String caseId = account.toString().replace("-", "") + "-" + System.currentTimeMillis();
        try {
            cases.replay(account, caseId);
        } catch (IOException error) {
            logger.warn("Could not record BAC replay request", error);
            disconnect(player, banMessage());
            return;
        }
        var request = new ReplayKick(caseId);
        replayKicks.put(player, request);
        proxy.getScheduler().buildTask(this, () -> {
            if (replayKicks.remove(player, request)) player.disconnect(banMessage());
        }).delay(Duration.ofSeconds(1)).schedule();
        boolean sent = backend.get().sendPluginMessage(BACKEND, IntegrityProtocol.backendGrant(config.backendKey,
            account, System.currentTimeMillis() + 30_000L, "badlion.replay." + caseId));
        if (!sent && replayKicks.remove(player, request)) disconnect(player, banMessage());
    }

    private Component banMessage() {
        Settings config = settings;
        String appeal = config.appealHost.isEmpty() ? "" : "\nHelp: " + config.appealHost;
        return error("Your account has an active Badlion Anti-Cheat ban." + appeal);
    }

    private static Component error(String message) {
        return Component.text(message, NamedTextColor.RED);
    }

    private static String host(InboundConnection connection) {
        return connection.getVirtualHost().map(InetSocketAddress::getHostString).map(BadlionAntiCheat::normalizeHost).orElse("");
    }

    private static String normalizeHost(String host) {
        return host.toLowerCase(Locale.ROOT).replaceFirst("\\.$", "");
    }

    private static LoginKey loginKey(InboundConnection connection, String user) {
        return new LoginKey(connection.getRemoteAddress(), host(connection), user.toLowerCase(Locale.ROOT));
    }

    private record LoginKey(InetSocketAddress address, String host, String username) {}
    private record Pending(Profiles.Match match, String nativeObservation, long expiresAt) {}
    private record LegacyCheck(RegisteredServer destination, byte[] nonce, long expiresAt) {}

    private record Settings(boolean enabled, Set<String> hosts, Set<String> backends, String verificationServer, String appealHost,
                            String permission, Set<UUID> permissionPlayers, byte[] backendKey, URI blocklist, boolean signedProfiles,
                            Set<String> enhancedBackends, Set<String> runtimeBackends, Set<String> legacyBackends, Set<String> revokedProfiles,
                            Set<String> revokedClients) {
        static Settings load(Path file) throws IOException {
            var settings = Profiles.load(file);
            boolean enabled = Boolean.parseBoolean(settings.getProperty("enabled", "false"));
            var hosts = split(settings.getProperty("protected-hosts", "")).stream()
                .map(BadlionAntiCheat::normalizeHost).collect(Collectors.toUnmodifiableSet());
            var backends = split(settings.getProperty("protected-servers", ""));
            String verification = settings.getProperty("verification-server", "").trim();
            String appeal = normalizeHost(settings.getProperty("appeal-host", "").trim());
            if ((enabled && (hosts.isEmpty() || backends.isEmpty())) || hosts.contains(appeal)) {
                throw new IOException("Set protected-hosts and protected-servers and use a separate appeal-host");
            }
            if (backends.contains(verification)) throw new IOException("Use a separate verification-server");
            String permission = settings.getProperty("permission", "").trim();
            if (!permission.isEmpty() && !IntegrityProtocol.validPermission(permission)) {
                throw new IOException("Invalid session permission");
            }
            var players = split(settings.getProperty("permission-players", "")).stream()
                .map(UUID::fromString).collect(Collectors.toUnmodifiableSet());
            String key = settings.getProperty("backend-key", "").trim();
            if (!key.isEmpty() && !key.matches("[a-f0-9]{64}")) throw new IOException("Invalid backend-key");
            var legacyBackends = split(settings.getProperty("legacy-backend-servers", ""));
            if (!backends.containsAll(legacyBackends) || (!legacyBackends.isEmpty() && key.isEmpty())) {
                throw new IOException("Legacy BAC backends require protected-servers entries and a backend-key");
            }
            URI blocklist = URI.create(settings.getProperty("blocklist-url", "https://169.58.79.130/v1/bac/blocklist").trim());
            if (!"https".equals(blocklist.getScheme()) || blocklist.getHost() == null || blocklist.getUserInfo() != null
                || blocklist.getQuery() != null || blocklist.getFragment() != null) throw new IOException("Invalid BAC blocklist URL");
            boolean signedProfiles = Boolean.parseBoolean(settings.getProperty("require-signed-profiles", "false"));
            var enhanced = split(settings.getProperty("enhanced-trust-servers", ""));
            var runtime = split(settings.getProperty("runtime-profile-servers", ""));
            if (!backends.containsAll(enhanced) || !backends.containsAll(runtime)) throw new IOException("Trust requirements are only valid for BAC backends");
            var revoked = revokedProfiles(settings);
            return new Settings(enabled, hosts, backends, verification, appeal, permission, players, HexFormat.of().parseHex(key),
                blocklist, signedProfiles, enhanced, runtime, legacyBackends, revoked, revokedClients(settings));
        }

        private static Set<String> revokedClients(java.util.Properties settings) throws IOException {
            var revoked = split(settings.getProperty("revoked-client-sha256", ""));
            if (revoked.size() > 256 || revoked.stream().anyMatch(value -> !value.matches("[0-9a-f]{64}"))) {
                throw new IOException("Invalid BAC client release revocation list");
            }
            return revoked;
        }

        private static Set<String> revokedProfiles(java.util.Properties settings) throws IOException {
            var revoked = split(settings.getProperty("revoked-profiles", ""));
            if (revoked.size() > 128 || revoked.stream().anyMatch(name -> !name.matches("[a-zA-Z0-9._-]{1,120}\\.(bac|properties)"))) {
                throw new IOException("Invalid BAC revoked profile list");
            }
            return revoked;
        }

        private static Set<String> split(String values) {
            return Arrays.stream(values.split(",")).map(String::trim).filter(value -> !value.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
        }
    }

    private final class Moderation implements SimpleCommand {
        @Override
        public void execute(Invocation invocation) {
            var source = invocation.source();
            String[] args = invocation.arguments();
            if (args.length == 1 && args[0].equalsIgnoreCase("reload-profiles")
                && source == proxy.getConsoleCommandSource() && settings != null) {
                try {
                    var entries = Profiles.load(data.resolve("config.properties"));
                    profiles = new Profiles(data.resolve("profiles"), settings.signedProfiles, Settings.revokedProfiles(entries),
                        Settings.revokedClients(entries));
                    source.sendMessage(Component.text("BAC trust profiles reloaded."));
                } catch (IOException | RuntimeException invalid) {
                    logger.warn("Could not reload BAC trust profiles", invalid);
                    source.sendMessage(UNAVAILABLE);
                }
                return;
            }
            if (!source.hasPermission(ADMIN) || args.length < 2 || !args[0].equalsIgnoreCase("info")) {
                source.sendMessage(Component.text("Global BAC bans are managed in Discord. Local evidence: /bac info <UUID> [page]"));
                return;
            }
            try {
                Optional<Player> online = proxy.getPlayer(args[1]);
                UUID id = online.map(Player::getUniqueId).orElseGet(() -> UUID.fromString(args[1]));
                var record = cases.read(id);
                source.sendMessage(Component.text(id + " · " + record.getProperty("player", "Unknown player")));
                String status = blocklist.blocked(id) ? "Active global BAC ban" :
                    blocklist.available() ? "No active global BAC ban" : "Global BAC status unavailable";
                source.sendMessage(Component.text(status));
                online.ifPresent(player -> {
                    VerificationSession session = sessions.get(player);
                    Profiles.Profile approval = session == null ? null : session.approval();
                    source.sendMessage(Component.text("Trust · " + trust(player)));
                    source.sendMessage(Component.text("Signed Java file reference · "
                        + (approval != null && approval.hasRuntimeCoverage() && trust(player) == TrustLevel.ENHANCED_VERIFIED
                           ? "Matched" : "Not verified")));
                });
                for (String field : List.of("report-at", "runtime-at", "runtime-digest", "replay-case", "replay-status")) {
                    if (record.containsKey(field)) source.sendMessage(Component.text(field + " · " + record.getProperty(field)));
                }
                String[] lines = record.getProperty("report", "No integrity report").split("\n");
                int pages = (lines.length + 7) / 8;
                int page = args.length >= 3 ? Integer.parseInt(args[2]) : 1;
                if (page < 1 || page > pages) throw new IllegalArgumentException("Invalid page");
                source.sendMessage(Component.text("Report (" + page + "/" + pages + ")"));
                for (int line = (page - 1) * 8; line < Math.min(lines.length, page * 8); line++) {
                    source.sendMessage(Component.text(lines[line]));
                }
            } catch (IllegalArgumentException invalid) {
                source.sendMessage(error("Invalid UUID or page."));
            } catch (IOException problem) {
                logger.error("Could not read the anti-cheat case", problem);
                source.sendMessage(UNAVAILABLE);
            }
        }
    }
}
