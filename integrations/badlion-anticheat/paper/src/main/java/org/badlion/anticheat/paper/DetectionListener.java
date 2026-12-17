package org.badlion.anticheat.paper;

import java.util.HashMap;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Locale;
import java.util.UUID;
import java.util.function.LongSupplier;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BoundingBox;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;

final class DetectionListener implements Listener {
    private static final long RATE_WINDOW_MS = 5_000;
    private static final long MOVEMENT_WINDOW_MS = 500;
    private static final long START = System.nanoTime();
    private static final long START_EPOCH_MS = System.currentTimeMillis();
    private final JavaPlugin plugin;
    private final LongSupplier clock;
    private final RiskEngine risk = new RiskEngine();
    private final java.util.LinkedHashMap<UUID, PlayerState> players = new java.util.LinkedHashMap<>(16, .75f, true);
    private static final int MAX_STATES = 1_024;
    private final EnumMap<RiskEngine.Check, DetectionMode> modes = new EnumMap<>(RiskEngine.Check.class);
    private final double meleeLimit;
    private final int placeLimit;
    private final int breakLimit;
    private final double movementLimit;
    private final int maxPing;
    private final double minTps;
    private final double maxJitter;
    private final double maxMspt;
    private final double angleLimit;
    private final double placementDistanceLimit;
    private final double inventoryMoveLimit;
    private long loadSampleAt = Long.MIN_VALUE;
    private double sampledTps;
    private double sampledMspt;
    private long nextStaffAlert;

    DetectionListener(JavaPlugin plugin) {
        this(plugin, DetectionListener::monotonicMillis);
    }

    DetectionListener(JavaPlugin plugin, LongSupplier clock) {
        this.plugin = plugin;
        this.clock = clock;
        var config = plugin.getConfig();
        meleeLimit = config.getDouble("detection.melee-distance-blocks", 6.0);
        placeLimit = config.getInt("detection.place-per-five-seconds", 40);
        breakLimit = config.getInt("detection.break-per-five-seconds", 80);
        movementLimit = config.getDouble("detection.horizontal-blocks-per-second", 18.0);
        maxPing = config.getInt("detection.max-ping-ms", 150);
        minTps = config.getDouble("detection.min-tps", 19);
        maxJitter = config.getDouble("detection.max-ping-variation-ms", 35);
        maxMspt = config.getDouble("detection.max-mspt", 45);
        angleLimit = config.getDouble("detection.stable-target-miss-degrees", 32);
        placementDistanceLimit = config.getDouble("detection.placement-support-distance-blocks", 8);
        inventoryMoveLimit = config.getDouble("detection.container-motion-blocks", 2.5);
        for (var check : RiskEngine.Check.values()) {
            String key = check.name().toLowerCase(Locale.ROOT).replace('_', '-');
            modes.put(check, DetectionMode.parse(config.getString("detection.modes." + key, "OBSERVE")));
        }
        if (!Double.isFinite(meleeLimit) || meleeLimit < 0 || !Double.isFinite(movementLimit) || movementLimit < 0
            || placeLimit < 0 || breakLimit < 0
            || maxPing < 0 || !Double.isFinite(minTps) || minTps <= 0 || minTps > 20
            || !validLimit(maxJitter) || !validLimit(maxMspt) || !validLimit(angleLimit) || angleLimit > 180
            || !validLimit(placementDistanceLimit) || !validLimit(inventoryMoveLimit)) {
            throw new IllegalArgumentException("Invalid BAC detection thresholds");
        }
    }

    private static boolean validLimit(double value) {
        return Double.isFinite(value) && value >= 0;
    }

    private boolean enabled(RiskEngine.Check check, double limit) {
        return limit > 0 && modes.get(check) != DetectionMode.DISABLED;
    }

    void register() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            long now = now();
            risk.expire(now);
            players.values().removeIf(state -> now - state.lastSeen >= 60_000);
        }, 20L, 20L);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void melee(EntityDamageByEntityEvent event) {
        if (event.getCause() != DamageCause.ENTITY_ATTACK
            || !(event.getDamager() instanceof Player attacker) || !(event.getEntity() instanceof Player target)
            || target.getWorld() != attacker.getWorld() || target.isInsideVehicle()) return;
        long now = now();
        var context = context(attacker, now);
        PlayerState targetState = players.get(target.getUniqueId());
        if (context == null || (targetState != null && now < targetState.teleportUntil)) return;
        var state = state(attacker, now);
        if (meleeLimit > 0) {
            var eye = attacker.getEyeLocation();
            observe(attacker, RiskEngine.Check.MELEE_DISTANCE,
                distance(eye.getX(), eye.getY(), eye.getZ(), target.getBoundingBox()), meleeLimit, context, now);
        }
        var hits = state.observations.landedHit(target.getUniqueId(), now);
        observe(attacker, RiskEngine.Check.LANDED_ATTACK_RATE, hits.hits(), 18, context, now);
        observe(attacker, RiskEngine.Check.RAPID_TARGET_SWITCH, hits.distinctTargets(), 4, context, now);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void attack(PrePlayerAttackEntityEvent event) {
        var check = RiskEngine.Check.STABLE_TARGET_LOOK_ANGLE;
        if (!enabled(check, angleLimit) || !event.willAttack() || !(event.getAttacked() instanceof Player target)) return;
        Player attacker = event.getPlayer();
        if (target.getWorld() != attacker.getWorld() || target.isInsideVehicle() || !target.isOnGround()
            || !attacker.isOnGround() || attacker.isInsideVehicle()) return;
        long now = now();
        var ownState = players.get(attacker.getUniqueId());
        var targetState = players.get(target.getUniqueId());
        if (ownState == null || targetState == null || now < ownState.velocityUntil || now < targetState.velocityUntil
            || now < targetState.teleportUntil || !ownState.stationary(now) || !targetState.stationary(now)) return;
        var context = context(attacker, now);
        if (context == null || context.ping > 75 || target.getPing() < 0 || target.getPing() > 100 || context.jitter > 15) return;
        var eye = attacker.getEyeLocation();
        var direction = eye.getDirection();
        var targetBox = target.getBoundingBox();
        var point = point(eye);
        var box = box(targetBox);
        double gap = box.distance(point);
        if (!Double.isFinite(gap) || gap < 1.0 || gap > 6.0) return;
        double degrees = box.angularMiss(point,
            new ObservationGeometry.Point(direction.getX(), direction.getY(), direction.getZ()), .35);
        observe(attacker, check, degrees, angleLimit, context, now);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void place(BlockPlaceEvent event) {
        var face = event.getBlockAgainst().getFace(event.getBlockPlaced());
        block(event.getPlayer(), RiskEngine.Check.BLOCK_PLACEMENT_RATE, placeLimit, face);
        var check = RiskEngine.Check.PLACEMENT_SUPPORT_DISTANCE;
        if (!enabled(check, placementDistanceLimit) || face == null || event instanceof org.bukkit.event.block.BlockMultiPlaceEvent) return;
        long now = now();
        var context = context(event.getPlayer(), now);
        if (context == null || context.ping > 100) return;
        var support = event.getBlockAgainst();
        if (support.getWorld() != event.getPlayer().getWorld()) return;
        double x = support.getX(), y = support.getY(), z = support.getZ();
        double distance = new ObservationGeometry.Box(x, y, z, x + 1, y + 1, z + 1)
            .distance(point(event.getPlayer().getEyeLocation()));
        observe(event.getPlayer(), check, distance, placementDistanceLimit, context, now);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void breakBlock(BlockBreakEvent event) {
        block(event.getPlayer(), RiskEngine.Check.BLOCK_BREAK_RATE, breakLimit, null);
    }

    private void block(Player player, RiskEngine.Check check, int limit, BlockFace face) {
        if (limit == 0 && face == null) return;
        long now = now();
        var context = context(player, now);
        if (context == null) return;
        var state = state(player, now);
        if (now - state.windowStart >= RATE_WINDOW_MS) {
            state.windowStart = now;
            state.placed = 0;
            state.broken = 0;
            state.faces.clear();
        }
        int count = check == RiskEngine.Check.BLOCK_PLACEMENT_RATE ? ++state.placed : ++state.broken;
        if (limit > 0 && count == limit + 1L) observe(player, check, count, limit, context, now);
        if (face != null) {
            state.faces.add(face);
            if (state.faces.size() >= 4 && count >= 30) {
                observe(player, RiskEngine.Check.DISTINCT_PLACEMENT_FACES, count, 29, context, now);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void teleport(PlayerTeleportEvent event) {
        long now = now();
        var state = state(event.getPlayer(), now);
        state.teleportUntil = now + 2_000;
        state.movement = null;
        state.observations.clearMovement();
        state.observations.clearCombat();
        state.container.closed();
        state.stationarySince = -1;
        state.placed = 0;
        state.broken = 0;
        state.faces.clear();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void velocity(PlayerVelocityEvent event) {
        long now = now();
        var state = state(event.getPlayer(), now);
        state.velocityUntil = now + 2_000;
        state.movement = null;
        state.observations.clearMovement();
        state.container.resetMotion();
        state.stationarySince = -1;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void move(PlayerMoveEvent event) {
        if (event instanceof PlayerTeleportEvent) return;
        Location to = event.getTo();
        Location from = event.getFrom();
        if (to == null || from.getWorld() != to.getWorld() || to.getWorld() == null) return;
        Player player = event.getPlayer();
        long now = now();
        var state = state(player, now);
        if (now < state.velocityUntil || now < state.teleportUntil || !canSampleMovement(player)) {
            state.movement = null;
            state.observations.clearMovement();
            state.container.resetMotion();
            state.stationarySince = -1;
            return;
        }
        double dx = to.getX() - from.getX();
        double dy = to.getY() - from.getY();
        double dz = to.getZ() - from.getZ();
        double horizontalSquared = dx * dx + dz * dz;
        double squaredDistance = horizontalSquared + dy * dy;
        if (enabled(RiskEngine.Check.STABLE_TARGET_LOOK_ANGLE, angleLimit)
            && (state.stationarySince < 0 || !Double.isFinite(squaredDistance) || squaredDistance > .0004)) {
            state.stationarySince = now;
        }
        if (state.container.active()) {
            if (player.isOnGround() && Math.abs(dy) <= .1) {
                state.container.sample(now, Math.sqrt(horizontalSquared));
            } else {
                state.container.resetMotion();
            }
        }
        observeAirborne(player, to, state, now);
        if (movementLimit == 0 || !player.isOnGround() || (from.getX() == to.getX() && from.getZ() == to.getZ())) {
            if (!player.isOnGround()) state.movement = null;
            return;
        }
        var origin = state.movement;
        if (origin != null && now - origin.at < MOVEMENT_WINDOW_MS) return;
        if (!player.getActivePotionEffects().isEmpty() || !stableGround(to)) {
            state.movement = null;
            return;
        }
        state.movement = new MovementSample(now, to);
        if (origin == null || now - origin.at > 2 * MOVEMENT_WINDOW_MS || origin.world != to.getWorld()) return;
        var context = context(player, now);
        if (context == null) {
            state.movement = null;
            return;
        }
        double displacement = Math.hypot(to.getX() - origin.x, to.getZ() - origin.z);
        double blocksPerSecond = displacement * 1_000 / (now - origin.at);
        observe(player, RiskEngine.Check.HORIZONTAL_DISPLACEMENT, blocksPerSecond, movementLimit, context, now);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void inventoryOpen(InventoryOpenEvent event) {
        if (!enabled(RiskEngine.Check.CONTAINER_CLICK_WITH_MOVEMENT, inventoryMoveLimit)
            || !(event.getPlayer() instanceof Player player)) return;
        if (isTrackedContainer(event.getInventory().getType()) && event.getInventory().getLocation() != null) {
            long now = now();
            state(player, now).container.opened(now);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void inventoryClose(InventoryCloseEvent event) {
        var state = players.get(event.getPlayer().getUniqueId());
        if (state != null) state.container.closed();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void inventoryClick(InventoryClickEvent event) {
        if (!enabled(RiskEngine.Check.CONTAINER_CLICK_WITH_MOVEMENT, inventoryMoveLimit)
            || !(event.getWhoClicked() instanceof Player player) || event.getClickedInventory() != event.getView().getTopInventory()
            || !isTrackedContainer(event.getView().getTopInventory().getType())) return;
        var state = players.get(player.getUniqueId());
        long now = now();
        if (state == null || now < state.velocityUntil || !canSampleMovement(player) || !player.isOnGround()
            || !player.getActivePotionEffects().isEmpty()) return;
        double distance = state.container.distanceAtClick(now);
        if (distance <= inventoryMoveLimit) return;
        var context = context(player, now);
        if (context != null && context.ping <= 100) {
            observe(player, RiskEngine.Check.CONTAINER_CLICK_WITH_MOVEMENT, distance, inventoryMoveLimit, context, now);
        }
    }

    private static boolean isTrackedContainer(InventoryType type) {
        return type == InventoryType.CHEST || type == InventoryType.BARREL || type == InventoryType.SHULKER_BOX;
    }

    private void observeAirborne(Player player, Location to, PlayerState state, long now) {
        if (modes.get(RiskEngine.Check.UNSUPPORTED_HOVER) == DetectionMode.DISABLED) return;
        if (player.isOnGround()) {
            state.observations.clearMovement();
            return;
        }
        if (!state.observations.movementSampleDue(now)) return;
        var context = context(player, now);
        if (context == null || !player.getActivePotionEffects().isEmpty()) {
            state.observations.clearMovement();
            return;
        }
        var position = new PlayerObservations.Position(now, to.getX(), to.getY(), to.getZ(), to.getYaw(), to.getPitch(), false);
        long duration = state.observations.unsupportedDuration(position, hasNearbySupport(to));
        observe(player, RiskEngine.Check.UNSUPPORTED_HOVER, duration, 1_500, context, now);
    }

    private static boolean hasNearbySupport(Location position) {
        var world = position.getWorld();
        for (int x = position.getBlockX() - 1; x <= position.getBlockX() + 1; x++) {
            for (int z = position.getBlockZ() - 1; z <= position.getBlockZ() + 1; z++) {
                if (!world.isChunkLoaded(x >> 4, z >> 4)) return true;
                for (int y = position.getBlockY() - 2; y <= position.getBlockY(); y++) {
                    if (!world.getBlockAt(x, y, z).getType().isAir()) return true;
                }
            }
        }
        return false;
    }

    private static boolean canSampleMovement(Player player) {
        return player.getGameMode() == GameMode.SURVIVAL
            && !(player.isInsideVehicle() || player.isFlying() || player.isGliding()
            || player.isSwimming() || player.isRiptiding() || player.isInWater() || player.isInLava());
    }

    private static boolean stableGround(Location location) {
        Material ground = location.clone().subtract(0, .1, 0).getBlock().getType();
        return switch (ground) {
            case STONE, COBBLESTONE, DEEPSLATE, COBBLED_DEEPSLATE, GRASS_BLOCK, DIRT, COARSE_DIRT,
                 ANDESITE, DIORITE, GRANITE, STONE_BRICKS, SMOOTH_STONE, OAK_PLANKS, SPRUCE_PLANKS,
                 BIRCH_PLANKS, JUNGLE_PLANKS, ACACIA_PLANKS, DARK_OAK_PLANKS -> true;
            default -> false;
        };
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) {
        players.remove(event.getPlayer().getUniqueId());
    }

    void review(CommandSender sender, String[] args) {
        UUID account = null;
        String verb = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if (verb.equals("checks") || verb.equals("status")) {
            sender.sendMessage("BAC detection · " + players.size() + " tracked players");
            for (var check : RiskEngine.Check.values()) {
                sender.sendMessage(check.name() + " · " + modes.get(check) + " · " + risk.total(check) + " findings"
                    + " · " + check.maturity);
            }
            return;
        }
        if (verb.equals("alerts")) {
            show(sender, risk.queued(10));
            return;
        }
        if (!verb.isEmpty()) {
            try {
                account = UUID.fromString((verb.equals("player") || verb.equals("history")) && args.length == 2 ? args[1] : verb);
            } catch (IllegalArgumentException invalid) {
                sender.sendMessage("Usage /bacreview [UUID|checks|status|alerts|player UUID|history UUID]");
                return;
            }
        }
        show(sender, risk.recent(account, 10));
    }

    private static void show(CommandSender sender, java.util.List<RiskEngine.Finding> findings) {
        if (findings.isEmpty()) sender.sendMessage("No recent BAC observations for review.");
        for (var finding : findings) {
            sender.sendMessage(String.format(Locale.ROOT, "%s %s %s %s %.2f > %.2f | %d ms | %.2f TPS | %d violations · %.0f%% confidence",
                finding.id(), finding.player(), finding.level(), finding.check(), finding.measured(), finding.limit(),
                finding.ping(), finding.tps(), finding.violations(), finding.confidence() * 100));
        }
    }

    java.util.List<RiskEngine.Finding> observations(UUID player) {
        return risk.recent(player, 32);
    }

    private Context context(Player player, long now) {
        if (player.getGameMode() != GameMode.SURVIVAL || player.isInsideVehicle()) return null;
        var state = players.get(player.getUniqueId());
        if (state != null && now < state.teleportUntil) return null;
        int ping = player.getPing();
        if (loadSampleAt == Long.MIN_VALUE || now - loadSampleAt >= 250) {
            double[] ticks = plugin.getServer().getTPS();
            sampledTps = ticks == null || ticks.length == 0 ? Double.NaN : ticks[0];
            sampledMspt = plugin.getServer().getAverageTickTime();
            loadSampleAt = now;
        }
        if (ping < 0 || ping > maxPing || !Double.isFinite(sampledTps) || sampledTps < minTps
            || !Double.isFinite(sampledMspt) || sampledMspt < 0 || (maxMspt > 0 && sampledMspt > maxMspt)) return null;
        double jitter = state(player, now).observations.pingVariation(ping, now);
        return jitter > maxJitter ? null : new Context(ping, sampledTps, jitter, sampledMspt);
    }

    private PlayerState state(Player player, long now) {
        var state = players.computeIfAbsent(player.getUniqueId(), ignored -> new PlayerState());
        if (players.size() > MAX_STATES) players.pollFirstEntry();
        state.lastSeen = now;
        return state;
    }

    private void observe(Player player, RiskEngine.Check check, double measured, double limit, Context context, long now) {
        var mode = modes.get(check);
        var finding = risk.observe(player.getUniqueId(), check, measured, limit, context.ping, context.tps, context.jitter,
            context.mspt, now, mode);
        if (mode == DetectionMode.ALERT && finding != null && finding.level() == RiskEngine.Level.MEDIUM && now >= nextStaffAlert) {
            nextStaffAlert = now + 5_000;
            for (var viewer : plugin.getServer().getOnlinePlayers()) {
                if (viewer.hasPermission("badlion.anticheat.review")) {
                    viewer.sendMessage("BAC observation " + finding.check() + " for " + player.getName() + " · /bacreview player " + finding.player());
                }
            }
        }
    }

    static double distance(double x, double y, double z, BoundingBox box) {
        return box(box).distance(new ObservationGeometry.Point(x, y, z));
    }

    private static ObservationGeometry.Point point(Location location) {
        return new ObservationGeometry.Point(location.getX(), location.getY(), location.getZ());
    }

    private static ObservationGeometry.Box box(BoundingBox box) {
        return new ObservationGeometry.Box(box.getMinX(), box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ());
    }

    private long now() { return clock.getAsLong(); }
    private static long monotonicMillis() { return (System.nanoTime() - START) / 1_000_000L; }
    static long epochMillis(long observedAt) { return START_EPOCH_MS + observedAt; }
    private record Context(int ping, double tps, double jitter, double mspt) {}
    private record MovementSample(long at, double x, double z, org.bukkit.World world) {
        private MovementSample(long at, Location location) {
            this(at, location.getX(), location.getZ(), location.getWorld());
        }
    }
    private static final class PlayerState {
        long lastSeen;
        long windowStart;
        long teleportUntil;
        long velocityUntil;
        long stationarySince = -1;
        MovementSample movement;
        int placed;
        int broken;
        final PlayerObservations observations = new PlayerObservations();
        final ContainerMovement container = new ContainerMovement();
        final EnumSet<BlockFace> faces = EnumSet.noneOf(BlockFace.class);

        boolean stationary(long now) {
            return stationarySince >= 0 && now - stationarySince >= 200;
        }
    }
}
