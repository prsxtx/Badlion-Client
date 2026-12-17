package org.polyfrost.oneconfig.api.config.v1;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.Properties;
import java.util.stream.Stream;

/** Lossless local profile recovery. Moves are on the same volume and never replace an existing profile. */
public final class ProfileTrash {
    public record Entry(String id, String name, long deletedAt, String icon, boolean favorite) {}
    private ProfileTrash() {}

    private static Path root(Path profiles) throws IOException {
        Files.createDirectories(profiles);
        Path parent = profiles.toRealPath();
        Path root = parent.resolve(".deleted");
        if (Files.isSymbolicLink(root)) throw new IOException("Deleted-profile folder cannot be a symbolic link");
        Files.createDirectories(root);
        if (!root.toRealPath().getParent().equals(parent)) throw new IOException("Invalid deleted-profile folder");
        return root;
    }

    private static String name(String name) {
        if (name == null || name.isBlank() || name.startsWith(".") || name.contains("/") || name.contains("\\")
                || name.codePoints().anyMatch(Character::isISOControl) || name.contains(":")) throw new IllegalArgumentException("Invalid profile name");
        return name;
    }

    public static Entry store(Path profiles, String name, String icon, boolean favorite) throws IOException {
        name(name);
        Path area = root(profiles), source = area.getParent().resolve(name);
        if (!Files.isDirectory(source, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(source)) throw new IOException("Profile folder unavailable");
        // A saved nested link could escape the profile during a later export/import; keep the tree closed.
        try (Stream<Path> tree = Files.walk(source)) {
            if (tree.anyMatch(Files::isSymbolicLink)) throw new IOException("Profile contains symbolic links");
        }
        String id = UUID.randomUUID().toString();
        Entry entry = new Entry(id, name, System.currentTimeMillis(), icon, favorite);
        Path directory = Files.createDirectory(area.resolve(id));
        Properties metadata = new Properties();
        metadata.setProperty("name", name); metadata.setProperty("deletedAt", Long.toString(entry.deletedAt()));
        metadata.setProperty("icon", icon == null ? "" : icon); metadata.setProperty("favorite", Boolean.toString(favorite));
        try {
            try (Writer writer = Files.newBufferedWriter(directory.resolve("entry.properties"), StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW)) { metadata.store(writer, "Recoverable OneConfig profile"); }
            Files.move(source, directory.resolve("profile"));
            return entry;
        } catch (IOException failure) {
            if (!Files.exists(directory.resolve("profile"))) {
                Files.deleteIfExists(directory.resolve("entry.properties")); Files.delete(directory);
            }
            throw failure;
        }
    }

    public static List<Entry> list(Path profiles) throws IOException {
        Path area = root(profiles);
        List<Entry> entries = new ArrayList<>();
        try (Stream<Path> children = Files.list(area)) {
            for (Path directory : children.limit(10000).toList()) {
                try { Entry value = read(area, directory.getFileName().toString()); if (value != null) entries.add(value); }
                catch (IllegalArgumentException | IOException ignored) { /* Unrelated or corrupted folders are never restored. */ }
            }
        }
        entries.sort(Comparator.comparingLong(Entry::deletedAt).reversed());
        return List.copyOf(entries);
    }

    private static Entry read(Path area, String id) throws IOException {
        if (!UUID.fromString(id).toString().equals(id)) throw new IllegalArgumentException("Invalid deleted-profile ID");
        Path directory = area.resolve(id), metadata = directory.resolve("entry.properties"), content = directory.resolve("profile");
        if (Files.isSymbolicLink(directory) || Files.isSymbolicLink(metadata) || Files.isSymbolicLink(content)
                || !Files.isRegularFile(metadata, LinkOption.NOFOLLOW_LINKS) || Files.size(metadata) > 4096
                || !Files.isDirectory(content, LinkOption.NOFOLLOW_LINKS)) return null;
        Properties values = new Properties();
        try (Reader reader = Files.newBufferedReader(metadata, StandardCharsets.UTF_8)) { values.load(reader); }
        return new Entry(id, name(values.getProperty("name")), Long.parseLong(values.getProperty("deletedAt")),
                values.getProperty("icon", "").isBlank() ? null : values.getProperty("icon"), Boolean.parseBoolean(values.getProperty("favorite")));
    }

    public static Entry restore(Path profiles, String id) throws IOException {
        Path area = root(profiles); Entry entry = read(area, id);
        if (entry == null) throw new IOException("Deleted profile unavailable");
        Path directory = area.resolve(id), content = directory.resolve("profile"), target = area.getParent().resolve(entry.name());
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) throw new FileAlreadyExistsException("A profile named " + entry.name() + " already exists; rename it before restoring");
        try (Stream<Path> tree = Files.walk(content)) {
            if (tree.anyMatch(Files::isSymbolicLink)) throw new IOException("Deleted profile contains symbolic links");
        }
        Files.move(content, target);
        // The move completed: stale metadata cleanup must not misreport a failed restore.
        try { Files.deleteIfExists(directory.resolve("entry.properties")); Files.delete(directory); } catch (IOException ignored) { }
        return entry;
    }
}
