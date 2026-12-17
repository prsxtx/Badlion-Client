package org.badlion.anticheat.velocity;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.Properties;
import java.util.UUID;
import java.util.function.Consumer;

final class Cases {
    private final Path folder;

    Cases(Path folder) throws IOException {
        this.folder = Files.createDirectories(folder);
    }

    synchronized Properties read(UUID player) throws IOException {
        Path file = path(player);
        return Files.exists(file) ? Profiles.load(file) : new Properties();
    }

    void flag(UUID player, String name, String report) throws IOException {
        update(player, data -> {
            data.setProperty("player", name);
            data.setProperty("report-at", Instant.now().toString());
            data.setProperty("report", report);
        });
    }

    void replay(UUID player, String caseId) throws IOException {
        update(player, data -> {
            data.setProperty("replay-case", caseId);
            data.setProperty("replay-status", "requested");
        });
    }

    synchronized void replaySaved(UUID player, String caseId) throws IOException {
        var data = read(player);
        if (!caseId.equals(data.getProperty("replay-case"))) return;
        data.setProperty("replay-status", "saved");
        save(player, data);
    }

    synchronized void observeNative(UUID player, String name, String digest) throws IOException {
        var data = read(player);
        if (digest.equals(data.getProperty("runtime-digest"))) return;
        data.setProperty("player", name);
        data.setProperty("runtime-at", Instant.now().toString());
        data.setProperty("runtime-digest", digest);
        save(player, data);
    }

    private synchronized void update(UUID player, Consumer<Properties> change) throws IOException {
        var data = read(player);
        change.accept(data);
        save(player, data);
    }

    private void save(UUID player, Properties data) throws IOException {
        Path temporary = Files.createTempFile(folder, player + "-", ".tmp");
        try {
            try (var output = Files.newOutputStream(temporary)) {
                data.store(output, "Badlion Anti-Cheat moderation record");
            }
            Files.move(temporary, path(player), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private Path path(UUID player) {
        return folder.resolve(player + ".properties");
    }
}
