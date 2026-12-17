package org.badlion.anticheat.spigot;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.model.user.User;
import net.luckperms.api.node.Node;
import org.badlion.anticheat.BackendProtocol;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

public final class BadlionVerification extends JavaPlugin implements Listener {
    private static final String CHECK = " " + ChatColor.GREEN + "\u2713" + ChatColor.RESET;
    private final Map<UUID, Verification> verified = new HashMap<>();
    private byte[] key;
    private String allowedPermission;
    private String luckPermsPermission;
    private LuckPerms luckPerms;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        String secret = getConfig().getString("backend-key", "").trim();
        allowedPermission = getConfig().getString("allowed-permission", "").trim();
        luckPermsPermission = getConfig().getString("luckperms-permission", "").trim();
        if (!secret.matches("[0-9a-f]{64}")
            || (!allowedPermission.isEmpty() && !BackendProtocol.validPermission(allowedPermission))
            || (!luckPermsPermission.isEmpty() && !BackendProtocol.validPermission(luckPermsPermission))) {
            getLogger().warning("Configure the BAC backend key and permission names in config.yml.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        key = new byte[32];
        for (int i = 0; i < key.length; i++) {
            key[i] = (byte) Integer.parseInt(secret.substring(i * 2, i * 2 + 2), 16);
        }
        if (!luckPermsPermission.isEmpty()) {
            if (getServer().getPluginManager().isPluginEnabled("LuckPerms")) {
                luckPerms = getServer().getServicesManager().load(LuckPerms.class);
            }
            if (luckPerms == null) getLogger().warning("BAC session permission needs LuckPerms v5 on this backend.");
        }
        getServer().getMessenger().registerIncomingPluginChannel(this, BackendProtocol.LEGACY_CHANNEL, this::receive);
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getScheduler().runTaskTimer(this, this::expire, 20L, 20L);
    }

    private void receive(String channel, Player player, byte[] data) {
        BackendProtocol.Grant grant = BackendProtocol.decode(key, player.getUniqueId(), System.currentTimeMillis(), data);
        if (grant == null || (!grant.permission().isEmpty() && !BackendProtocol.validPermission(grant.permission()))) return;
        if (getServer().isPrimaryThread()) apply(player, grant);
        else getServer().getScheduler().runTask(this, () -> apply(player, grant));
    }

    private void apply(Player player, BackendProtocol.Grant grant) {
        UUID account = player.getUniqueId();
        if (!player.isOnline() || getServer().getPlayer(account) != player
            || grant.expiresAt() <= System.currentTimeMillis()) return;
        Verification verification = verified.get(account);
        if (verification == null || verification.player != player) {
            if (verification != null) verification.clear();
            verification = new Verification(player);
            verified.put(account, verification);
        }
        if (grant.expiresAt() <= verification.expiresAt) return;
        verification.expiresAt = grant.expiresAt();
        verification.bukkitPermission(!allowedPermission.isEmpty() && allowedPermission.equals(grant.permission()));
        verification.luckPermsPermission();
        verification.decorate();
    }

    @EventHandler
    public void playerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        Verification verification = verified.get(player.getUniqueId());
        if (verification != null && verification.player == player) {
            verified.remove(player.getUniqueId());
            verification.clear();
        }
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
        getServer().getMessenger().unregisterIncomingPluginChannel(this);
        verified.values().forEach(Verification::clear);
        verified.clear();
        if (key != null) java.util.Arrays.fill(key, (byte) 0);
    }

    private final class Verification {
        private final Player player;
        private PermissionAttachment attachment;
        private User permissionUser;
        private Node permissionNode;
        private String originalTab;
        private String decoratedTab;
        private Team team;
        private long expiresAt;

        Verification(Player player) {
            this.player = player;
        }

        void decorate() {
            String currentTab = player.getPlayerListName();
            if (decoratedTab == null || !Objects.equals(currentTab, decoratedTab)) {
                String decorated = (currentTab == null ? player.getName() : currentTab) + CHECK;
                try {
                    player.setPlayerListName(decorated);
                    originalTab = currentTab;
                    decoratedTab = decorated;
                } catch (IllegalArgumentException ignored) {
                    // Some legacy forks or plugins enforce a shorter player-list name.
                }
            }
            Scoreboard board = getServer().getScoreboardManager().getMainScoreboard();
            String entry = player.getName();
            String name = "bac_" + player.getUniqueId().toString().replace("-", "").substring(0, 12);
            if ((team == null || team.getScoreboard() == null) && board.getEntryTeam(entry) == null
                && board.getTeam(name) == null) {
                team = board.registerNewTeam(name);
                team.setSuffix(CHECK);
                team.addEntry(entry);
            }
        }

        void bukkitPermission(boolean allowed) {
            if (allowed && attachment == null) {
                attachment = player.addAttachment(BadlionVerification.this, allowedPermission, true);
            } else if (!allowed && attachment != null) {
                attachment.remove();
                attachment = null;
            }
        }

        void luckPermsPermission() {
            if (luckPerms == null) return;
            User user = luckPerms.getUserManager().getUser(player.getUniqueId());
            if (user == null) return;
            clearLuckPermsPermission();
            if (user.transientData().toCollection().stream().anyMatch(node -> node.getKey().equals(luckPermsPermission))) return;
            Node node = Node.builder(luckPermsPermission).expiry(Instant.ofEpochMilli(expiresAt)).build();
            if (user.transientData().add(node).wasSuccessful()) {
                permissionUser = user;
                permissionNode = node;
            }
        }

        void clearLuckPermsPermission() {
            if (permissionUser == null) return;
            permissionUser.transientData().remove(permissionNode);
            permissionUser = null;
            permissionNode = null;
        }

        void clear() {
            bukkitPermission(false);
            clearLuckPermsPermission();
            if (decoratedTab != null && Objects.equals(decoratedTab, player.getPlayerListName())) {
                player.setPlayerListName(originalTab);
            }
            if (team != null && team.getScoreboard() != null) team.unregister();
        }
    }
}
