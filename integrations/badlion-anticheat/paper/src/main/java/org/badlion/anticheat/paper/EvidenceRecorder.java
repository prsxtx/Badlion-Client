package org.badlion.anticheat.paper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** Bounded server-observed movement/event evidence. It does not record packets, chat or client files. */
final class EvidenceRecorder implements Listener, AutoCloseable {
    private record Pose(UUID uuid, String name, UUID world, double x, double y, double z, float yaw, float pitch,
                        double health, int ping) {}
    private record Frame(long at, double tps, List<Pose> players) {}
    private record Action(long at, UUID actor, String type, String target) {}
    private final JavaPlugin plugin;
    private final Path folder;
    private final ArrayDeque<Frame> frames = new ArrayDeque<>();
    private final ArrayDeque<Action> actions = new ArrayDeque<>();
    private final ThreadPoolExecutor writer = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(16), action -> {
        Thread thread = new Thread(action, "badlion-evidence-writer"); thread.setDaemon(true); return thread;
    });
    private final int seconds;
    private final long storageLimit;
    private final java.util.Set<String> accepted = new java.util.LinkedHashSet<>();
    EvidenceRecorder(JavaPlugin plugin) {
        this.plugin = plugin;
        folder = plugin.getDataFolder().toPath().resolve("replays");
        seconds = Math.max(10, Math.min(120, plugin.getConfig().getInt("replay.seconds", 60)));
        storageLimit = Math.max(32L, Math.min(8192L, plugin.getConfig().getLong("replay.max-storage-mib", 512))) * 1024 * 1024;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::sample, 4L, 4L);
        try {
            Files.createDirectories(folder);
            try (var input = plugin.getResource("replay-viewer.html")) { if (input != null) Files.copy(input, folder.resolve("viewer.html"), StandardCopyOption.REPLACE_EXISTING); }
        } catch (IOException failure) { plugin.getLogger().warning("Could not prepare the replay evidence folder"); }
    }
    private void sample() {
        long now = System.currentTimeMillis();
        List<Pose> poses = new ArrayList<>();
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (poses.size() >= 128) break;
            var location = player.getLocation();
            double health = player.getHealth();
            if (!Double.isFinite(location.getX()) || !Double.isFinite(location.getY()) || !Double.isFinite(location.getZ())
                || !Float.isFinite(location.getYaw()) || !Float.isFinite(location.getPitch()) || !Double.isFinite(health)) continue;
            poses.add(new Pose(player.getUniqueId(), player.getName(), player.getWorld().getUID(),
                location.getX(), location.getY(), location.getZ(), location.getYaw(), location.getPitch(), health, player.getPing()));
        }
        double[] tps = plugin.getServer().getTPS();
        double rate = tps == null || tps.length == 0 ? Double.NaN : tps[0];
        frames.addLast(new Frame(now, rate, List.copyOf(poses)));
        while (!frames.isEmpty() && (frames.size() > seconds * 5 + 1 || now - frames.peekFirst().at > seconds * 1000L)) frames.removeFirst();
        while (!actions.isEmpty() && (actions.size() > 2000 || now - actions.peekFirst().at > seconds * 1000L)) actions.removeFirst();
    }
    private void action(Player actor, String type, String target) {
        actions.addLast(new Action(System.currentTimeMillis(), actor.getUniqueId(), type, target));
        while (actions.size() > 2000) actions.removeFirst();
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void damage(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player player) action(player, "damage", event.getEntity().getUniqueId().toString());
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void attack(PrePlayerAttackEntityEvent event) {
        if (event.willAttack()) action(event.getPlayer(), "attack", event.getAttacked().getUniqueId().toString());
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void velocity(PlayerVelocityEvent event) {
        var velocity = event.getVelocity();
        action(event.getPlayer(), "velocity", String.format(java.util.Locale.ROOT, "%.3f, %.3f, %.3f",
            velocity.getX(), velocity.getY(), velocity.getZ()));
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void place(BlockPlaceEvent event) { action(event.getPlayer(), "place", event.getBlock().getType().name()); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void breakBlock(BlockBreakEvent event) { action(event.getPlayer(), "break", event.getBlock().getType().name()); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void teleport(PlayerTeleportEvent event) { action(event.getPlayer(), "teleport", event.getCause().name()); }
    boolean save(Player player, String caseId) {
        return save(player, caseId, () -> {});
    }

    boolean save(Player player, String caseId, Runnable onSaved) {
        return save(player, caseId, List.of(), onSaved);
    }

    boolean save(Player player, String caseId, List<RiskEngine.Finding> observations, Runnable onSaved) {
        if (!caseId.matches("[a-zA-Z0-9_-]{1,80}") || !accepted.add(caseId)) return false;
        while (accepted.size() > 256) accepted.remove(accepted.iterator().next());
        sample();
        UUID subject = player.getUniqueId();
        List<RiskEngine.Finding> findings = observations.stream().filter(finding -> finding.player().equals(subject))
            .limit(32).toList();
        List<Frame> snapshot = List.copyOf(frames); List<Action> events = List.copyOf(actions);
        if (snapshot.stream().noneMatch(frame -> frame.players.stream().anyMatch(pose -> pose.uuid.equals(subject)))) {
            plugin.getLogger().warning("Replay subject was outside the 128-player recording limit; no evidence claimed");
            return false;
        }
        try {
            writer.execute(() -> {
                if (write(subject, caseId, snapshot, events, findings)) onSaved.run();
            });
            return true;
        }
        catch (java.util.concurrent.RejectedExecutionException busy) { plugin.getLogger().warning("Replay writer queue is full; moderation record remains on the proxy"); return false; }
    }
    private boolean write(UUID subject, String caseId, List<Frame> frames, List<Action> events, List<RiskEngine.Finding> findings) {
        StringBuilder json = new StringBuilder("{\"format\":1,\"scope\":\"server-observed-movement-and-events\",\"sampleHz\":5,\"subject\":").append(q(subject.toString())).append(",\"case\":").append(q(caseId)).append(",\"frames\":[");
        boolean comma = false;
        java.util.Set<UUID> visible = new java.util.HashSet<>();
        for (Frame frame : frames) {
            Pose center = frame.players.stream().filter(p -> p.uuid.equals(subject)).findFirst().orElse(null);
            if (center == null) continue;
            if (comma) json.append(','); comma = true;
            json.append("{\"at\":").append(frame.at).append(",\"tps\":");
            if (Double.isFinite(frame.tps)) json.append(frame.tps);
            else json.append("null");
            json.append(",\"players\":["); boolean poseComma = false;
            for (Pose pose : frame.players) {
                double dx = pose.x - center.x, dy = pose.y - center.y, dz = pose.z - center.z;
                if (!pose.world.equals(center.world) || dx * dx + dy * dy + dz * dz > 4096) continue;
                visible.add(pose.uuid);
                if (poseComma) json.append(','); poseComma = true;
                json.append("{\"uuid\":").append(q(pose.uuid.toString())).append(",\"name\":").append(q(pose.name)).append(",\"world\":").append(q(pose.world.toString()))
                    .append(",\"x\":").append(pose.x).append(",\"y\":").append(pose.y).append(",\"z\":").append(pose.z).append(",\"yaw\":").append(pose.yaw).append(",\"pitch\":").append(pose.pitch).append(",\"health\":").append(pose.health)
                    .append(",\"ping\":").append(pose.ping).append('}');
            }
            json.append("]}");
        }
        json.append("],\"events\":["); comma = false;
        for (Action event : events) if (visible.contains(event.actor)) {
            if (comma) json.append(','); comma = true;
            json.append("{\"at\":").append(event.at).append(",\"actor\":").append(q(event.actor.toString())).append(",\"type\":").append(q(event.type)).append(",\"target\":").append(q(event.target)).append('}');
        }
        json.append("],\"observations\":[");
        comma = false;
        for (var finding : findings) {
            if (comma) json.append(',');
            comma = true;
            json.append("{\"id\":").append(q(finding.id().toString()))
                .append(",\"at\":").append(DetectionListener.epochMillis(finding.at()))
                .append(",\"check\":").append(q(finding.check().name()))
                .append(",\"level\":").append(q(finding.level().name()))
                .append(",\"value\":").append(finding.measured()).append(",\"limit\":").append(finding.limit())
                .append(",\"violations\":").append(finding.violations()).append(",\"confidence\":").append(finding.confidence())
                .append(",\"ping\":").append(finding.ping()).append(",\"tps\":").append(finding.tps())
                .append(",\"mspt\":").append(finding.mspt()).append('}');
        }
        json.append("]}");
        Path temporary = folder.resolve(caseId + ".json.tmp");
        Path checksum = folder.resolve(caseId + ".json.sha256");
        Path result = folder.resolve(caseId + ".json");
        boolean checksumCreated = false;
        try {
            Files.createDirectories(folder);
            byte[] encoded = json.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
            long used = 0; int count = 0;
            try (var files = Files.newDirectoryStream(folder, "*.json")) {
                for (Path file : files) { used += Files.size(file); count++; }
            }
            if (count >= 2000 || used + encoded.length > storageLimit) {
                plugin.getLogger().warning("Replay storage limit reached; existing evidence is retained. Archive it before recording more cases.");
                return false;
            }
            if (Files.exists(result)) return false;
            var digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(encoded));
            Files.write(temporary, encoded);
            Files.writeString(checksum, digest + "\n", java.nio.file.StandardOpenOption.CREATE_NEW);
            checksumCreated = true;
            Files.move(temporary, result);
            plugin.getLogger().info("Replay evidence saved: " + caseId + ".json; open replays/viewer.html to inspect it");
            return true;
        } catch (IOException | java.security.NoSuchAlgorithmException failure) {
            try { Files.deleteIfExists(temporary); } catch (IOException ignored) { }
            if (checksumCreated) {
                try { Files.deleteIfExists(checksum); } catch (IOException ignored) { }
            }
            plugin.getLogger().warning("Could not write replay evidence: " + caseId);
            return false;
        }
    }
    private static String q(String value) {
        StringBuilder text = new StringBuilder("\"");
        for (char c : value.toCharArray()) {
            if (c == '\\' || c == '"') text.append('\\').append(c);
            else if (c < 32) text.append(String.format("\\u%04x", (int) c));
            else text.append(c);
        }
        return text.append('"').toString();
    }
    @Override public void close() {
        writer.shutdown();
        try { if (!writer.awaitTermination(5, TimeUnit.SECONDS)) plugin.getLogger().warning("Replay files are still being saved during shutdown"); }
        catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
    }
}
