package org.badlion.anticheat.paper;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.model.user.User;
import net.luckperms.api.node.Node;
import org.badlion.anticheat.IntegrityProtocol;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.Team;

import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.time.Instant;

public final class BadlionVerification extends JavaPlugin implements Listener {
    private static final Component CHECK = Component.text(" ✓", NamedTextColor.GREEN);
    private final Map<UUID, Verification> verified = new HashMap<>();
    private byte[] key;
    private String allowedPermission;
    private LuckPerms luckPerms;
    private String luckPermsPermission;
    private EvidenceRecorder evidence;
    private DetectionListener detection;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        String secret = getConfig().getString("backend-key", "");
        allowedPermission = getConfig().getString("allowed-permission", "").trim();
        luckPermsPermission = getConfig().getString("luckperms-permission", "").trim();
        if (!secret.matches("[0-9a-f]{64}")
            || (!allowedPermission.isEmpty() && !IntegrityProtocol.validPermission(allowedPermission))
            || (!luckPermsPermission.isEmpty() && !IntegrityProtocol.validPermission(luckPermsPermission))) {
            getLogger().warning("Configure the Badlion backend key and permitted permission in config.yml.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        key = HexFormat.of().parseHex(secret);
        if (!luckPermsPermission.isEmpty()) {
            if (getServer().getPluginManager().isPluginEnabled("LuckPerms")) {
                luckPerms = getServer().getServicesManager().load(LuckPerms.class);
            }
            if (luckPerms == null) getLogger().warning("BAC session permission needs LuckPerms on this backend.");
        }
        if (getConfig().getBoolean("replay.enabled", false)) evidence = new EvidenceRecorder(this);
        if (getConfig().getBoolean("detection.enabled", false)) {
            try {
                detection = new DetectionListener(this);
                detection.register();
            } catch (IllegalArgumentException invalid) {
                getLogger().warning(invalid.getMessage());
            }
        }
        java.util.Objects.requireNonNull(getCommand("bacreview")).setExecutor((sender, command, label, args) -> {
            if (args.length == 2 && args[0].equalsIgnoreCase("save")) {
                saveLocalReplay(sender, args[1]);
            } else if (detection != null) {
                detection.review(sender, args);
            } else {
                sender.sendMessage("BAC detection observations are disabled on this server.");
            }
            return true;
        });
        getServer().getMessenger().registerIncomingPluginChannel(this, IntegrityProtocol.BACKEND, this::receive);
        getServer().getMessenger().registerOutgoingPluginChannel(this, IntegrityProtocol.BACKEND);
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getScheduler().runTaskTimer(this, this::expire, 20L, 20L);
    }

    private void receive(String channel, Player player, byte[] data) {
        var grant = IntegrityProtocol.readBackendGrant(key, player.getUniqueId(), System.currentTimeMillis(), data);
        if (grant == null) return;
        if (getServer().isPrimaryThread()) apply(player, grant);
        else getServer().getScheduler().runTask(this, () -> apply(player, grant));
    }

    private void apply(Player player, IntegrityProtocol.BackendGrant grant) {
        if (!current(player) || grant.expiresAt() <= System.currentTimeMillis()) return;
        if (grant.permission().startsWith("badlion.replay.saved.")) return;
        if (grant.permission().startsWith("badlion.replay.")) {
            if (evidence == null) return;
            evidence.save(player, grant.permission().substring("badlion.replay.".length()), observations(player), () -> {
                if (!isEnabled()) return;
                getServer().getScheduler().runTask(this, () -> {
                    if (!current(player) || grant.expiresAt() <= System.currentTimeMillis()) return;
                    String receipt = "badlion.replay.saved." + grant.permission().substring("badlion.replay.".length());
                    player.sendPluginMessage(this, IntegrityProtocol.BACKEND,
                        IntegrityProtocol.backendGrant(key, player.getUniqueId(), grant.expiresAt(), receipt));
                });
            });
            return;
        }
        var verification = verified.computeIfAbsent(player.getUniqueId(), unused -> new Verification(player));
        if (grant.expiresAt() <= verification.expiresAt) return;
        verification.expiresAt = grant.expiresAt();
        verification.decorate();
        verification.permission(!allowedPermission.isEmpty() && allowedPermission.equals(grant.permission()));
        verification.luckPermsPermission();
    }

    private boolean current(Player player) {
        return player.isOnline() && getServer().getPlayer(player.getUniqueId()) == player;
    }

    private java.util.List<RiskEngine.Finding> observations(Player player) {
        return detection == null ? java.util.List.of() : detection.observations(player.getUniqueId());
    }

    private void saveLocalReplay(org.bukkit.command.CommandSender sender, String input) {
        if (evidence == null) {
            sender.sendMessage("BAC replay recording is disabled on this server.");
            return;
        }
        final UUID account;
        try {
            account = UUID.fromString(input);
        } catch (IllegalArgumentException invalid) {
            sender.sendMessage("Usage /bacreview save <UUID>");
            return;
        }
        var target = getServer().getPlayer(account);
        if (target == null) {
            sender.sendMessage("The replay subject must be online on this backend.");
            return;
        }
        String caseId = UUID.randomUUID().toString();
        if (evidence.save(target, caseId, observations(target), () -> {
            if (isEnabled()) getServer().getScheduler().runTask(this, () -> sender.sendMessage("BAC replay saved " + caseId));
        })) {
            sender.sendMessage("BAC replay requested " + caseId);
        } else {
            sender.sendMessage("BAC could not queue a replay for this account.");
        }
    }

    @EventHandler
    public void playerQuit(PlayerQuitEvent event) {
        var verification = verified.remove(event.getPlayer().getUniqueId());
        if (verification != null) verification.clear();
    }

    private void expire() {
        long now = System.currentTimeMillis();
        verified.values().removeIf(verification -> {
            if (verification.expiresAt > now) return false;
            verification.clear();
            return true;
        });
    }

    @Override
    public void onDisable() {
        if (evidence != null) evidence.close();
        verified.values().forEach(Verification::clear);
        verified.clear();
    }

    private final class Verification {
        private final Player player;
        private PermissionAttachment permission;
        private User permissionUser;
        private Node permissionNode;
        private Component originalTab;
        private Component decoratedTab;
        private Team team;
        private long expiresAt;

        private Verification(Player player) {
            this.player = player;
        }

        private void decorate() {
            Component current = player.playerListName();
            if (!current.equals(decoratedTab)) {
                originalTab = current;
                decoratedTab = current.append(CHECK);
                player.playerListName(decoratedTab);
            }
            var board = getServer().getScoreboardManager().getMainScoreboard();
            String entry = player.getName();
            String name = "bac_" + player.getUniqueId().toString().replace("-", "").substring(0, 12);
            if (team == null && board.getEntryTeam(entry) == null && board.getTeam(name) == null) {
                team = board.registerNewTeam(name);
                team.suffix(CHECK);
                team.addEntry(entry);
            }
        }

        private void permission(boolean allowed) {
            if (allowed && permission == null) {
                permission = player.addAttachment(BadlionVerification.this, allowedPermission, true);
            } else if (!allowed && permission != null) {
                permission.remove();
                permission = null;
            }
        }

        private void clear() {
            permission(false);
            if (permissionUser != null) permissionUser.transientData().remove(permissionNode);
            if (decoratedTab != null && decoratedTab.equals(player.playerListName())) player.playerListName(originalTab);
            if (team != null && team.getScoreboard() != null) team.unregister();
        }

        private void luckPermsPermission() {
            if (luckPerms == null) return;
            User user = luckPerms.getUserManager().getUser(player.getUniqueId());
            if (user == null) return;
            if (permissionUser != null) {
                permissionUser.transientData().remove(permissionNode);
                permissionUser = null;
                permissionNode = null;
            } else if (user.transientData().toCollection().stream().anyMatch(node -> node.getKey().equals(luckPermsPermission))) {
                return;
            }
            Node node = Node.builder(luckPermsPermission).expiry(Instant.ofEpochMilli(expiresAt)).build();
            if (user.transientData().add(node).wasSuccessful()) {
                permissionUser = user;
                permissionNode = node;
            }
        }
    }
}
