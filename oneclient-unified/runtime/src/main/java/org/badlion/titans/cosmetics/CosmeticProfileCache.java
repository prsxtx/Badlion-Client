package org.badlion.titans.cosmetics;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** A disposable on-disk warm cache for public appearance only. Called on a background thread. */
public final class CosmeticProfileCache {
    private static final int MAX_ENTRIES = 512;
    private static final int MAX_BYTES = 512 * 1024;
    private static final long TTL = Duration.ofMinutes(2).toMillis();
    private static final long SAVE_INTERVAL = Duration.ofSeconds(45).toMillis();

    public record Entry(Selection look, long checkedAt) {
        public boolean fresh(long now) { return checkedAt > 0 && now >= checkedAt && now - checkedAt < TTL; }
    }

    private final Path file;
    private Map<UUID, Entry> saved;

    public CosmeticProfileCache(Path file) { this.file = file; }

    public synchronized Map<UUID, Entry> load(long now) {
        if (saved == null) saved = read(now);
        saved.values().removeIf(entry -> !entry.fresh(now));
        return Map.copyOf(saved);
    }

    public static Map<UUID, Entry> appearances(Map<UUID, RemoteProfiles.Profile> profiles, long checkedAt) {
        Map<UUID, Entry> entries = new HashMap<>();
        profiles.forEach((id, profile) -> {
            Selection look = profile.selection().cachedAppearance();
            if (look.hasEquippedAppearance()) entries.put(id, new Entry(look, checkedAt));
        });
        return entries;
    }

    public static Map<UUID, Entry> refreshed(Map<UUID, Entry> previous, Map<UUID, Entry> looks, Collection<UUID> checked, long now) {
        Map<UUID, Entry> next = new HashMap<>(previous);
        next.keySet().removeAll(checked);
        next.putAll(looks);
        next.values().removeIf(entry -> !entry.fresh(now));
        if (next.size() > MAX_ENTRIES) next.keySet().removeAll(next.entrySet().stream()
            .sorted(Map.Entry.comparingByValue(Comparator.comparingLong(Entry::checkedAt)))
            .limit(next.size() - MAX_ENTRIES).map(Map.Entry::getKey).toList());
        return next;
    }

    /** An absent result explicitly removes the last look. A failed request never calls this method. */
    public synchronized void update(Map<UUID, Entry> looks, Collection<UUID> checked, long now) throws IOException {
        Map<UUID, Entry> next = new HashMap<>(load(now));
        boolean changed = false;
        for (UUID id : checked) {
            Entry replacement = looks.get(id);
            Entry previous = next.get(id);
            if (replacement == null) {
                changed |= next.remove(id) != null;
            } else if (previous == null || !previous.look().equals(replacement.look()) || now - previous.checkedAt() >= SAVE_INTERVAL) {
                next.put(id, replacement);
                changed = true;
            }
        }
        if (!changed) return;

        JsonObject contents = new JsonObject();
        JsonObject profiles = new JsonObject();
        contents.addProperty("version", 1);
        contents.add("profiles", profiles);
        Map<UUID, Entry> kept = new HashMap<>();
        next.entrySet().stream().sorted(Map.Entry.<UUID, Entry>comparingByValue(Comparator.comparingLong(Entry::checkedAt)).reversed())
            .limit(MAX_ENTRIES).forEach(item -> {
                JsonObject profile = new JsonObject();
                profile.addProperty("checkedAt", item.getValue().checkedAt());
                profile.add("look", item.getValue().look().json());
                profiles.add(item.getKey().toString(), profile);
                kept.put(item.getKey(), item.getValue());
            });
        byte[] bytes = contents.toString().getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_BYTES) throw new IOException("Cosmetics cache exceeds its size limit");
        Files.createDirectories(file.getParent());
        Path temporary = Files.createTempFile(file.getParent(), "cosmetics-", ".tmp");
        try {
            Files.write(temporary, bytes);
            try {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
            saved = kept;
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private Map<UUID, Entry> read(long now) {
        Map<UUID, Entry> entries = new HashMap<>();
        try (var input = Files.newInputStream(file)) {
            byte[] bytes = input.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) return entries;
            JsonObject document = new JsonParser().parse(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            if (document.get("version").getAsInt() != 1) return entries;
            var profiles = document.getAsJsonObject("profiles").entrySet();
            if (profiles.size() > MAX_ENTRIES) return entries;
            for (var item : profiles) {
                try {
                    UUID id = UUID.fromString(item.getKey());
                    JsonObject data = item.getValue().getAsJsonObject();
                    long checkedAt = data.get("checkedAt").getAsLong();
                    if (checkedAt <= 0 || checkedAt > now || now - checkedAt >= TTL) continue;
                    Selection look = new Selection(data.getAsJsonObject("look")).cachedAppearance();
                    if (look.hasEquippedAppearance()) entries.put(id, new Entry(look, checkedAt));
                } catch (RuntimeException invalidEntry) {
                    // A bad entry does not invalidate the other cached looks.
                }
            }
        } catch (IOException | RuntimeException invalidCache) {
            // A missing, partial or obsolete cache can always be rebuilt from the service.
        }
        return entries;
    }
}
