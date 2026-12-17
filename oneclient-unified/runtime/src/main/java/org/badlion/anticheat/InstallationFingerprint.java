package org.badlion.anticheat;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.metadata.ModOrigin;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.Locale;
import java.util.Set;
import java.util.Properties;
import java.util.TreeMap;

public final class InstallationFingerprint {
    private static final long MAX_JAR_BYTES = 1024L * 1024 * 1024;
    private static final long MAX_SCAN_BYTES = 2L * MAX_JAR_BYTES;

    private InstallationFingerprint() {}

    public static IntegrityProtocol.Report scan() throws IOException {
        var loader = FabricLoader.getInstance();
        String version = loader.getModContainer("minecraft").orElseThrow().getMetadata().getVersion().getFriendlyString();
        Map<String, String> report = new TreeMap<>();
        Map<Path, String> hashed = new HashMap<>();
        long remaining = MAX_SCAN_BYTES;
        for (var mod : loader.getAllMods()) {
            var origin = mod.getOrigin();
            if (origin.getKind() != ModOrigin.Kind.PATH) continue;
            String id = mod.getMetadata().getId();
            var paths = origin.getPaths();
            for (int index = 0; index < paths.size(); index++) {
                Path originPath = paths.get(index);
                if (!originPath.getFileName().toString().endsWith(".jar")) continue;
                // Managed installs can link the active mod to the launcher's package cache.
                Path path = originPath.toRealPath();
                if (report.size() == IntegrityProtocol.MAX_FILES) throw new IOException("Too many loaded JARs");
                if (!hashed.containsKey(path)) {
                    var attributes = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                    if (!attributes.isRegularFile()) throw new IOException("A loaded JAR is not a regular file");
                    long size = attributes.size();
                    if (size > remaining || size > MAX_JAR_BYTES) throw new IOException("Installation report is too large");
                    hashed.put(path, hashStable(path, attributes));
                    remaining -= size;
                }
                report.put(index == 0 ? id : id + "." + index, hashed.get(path));
            }
        }
        return new IntegrityProtocol.Report(version, report);
    }

    public static void exportProfile(Path gameDirectory, IntegrityProtocol.Report report) throws IOException {
        export(gameDirectory.resolve("config/badlion-anticheat-profile.properties"), report, Set.of());
    }

    public static void exportStartProfile(Path gameDirectory, IntegrityProtocol.Report report, Set<String> approvedDlls) throws IOException {
        export(gameDirectory.resolve("config/badlion-bac-start-profile.properties"), report, approvedDlls);
    }

    private static void export(Path path, IntegrityProtocol.Report report, Set<String> approvedDlls) throws IOException {
        var profile = new Properties();
        profile.setProperty("minecraft", report.minecraft());
        report.fingerprints().forEach((id, hash) -> profile.setProperty("file." + id, hash));
        approvedDlls.forEach(hash -> profile.setProperty("dll." + hash, "true"));
        Files.createDirectories(path.getParent());
        try (var out = Files.newOutputStream(path)) {
            profile.store(out, "Badlion Anti-Cheat fingerprints from this installation");
        }
    }

    public static IntegrityProtocol.Report withLaunchFiles(IntegrityProtocol.Report mods) throws IOException {
        return withLaunchFiles(mods, false);
    }

    public static IntegrityProtocol.Report withLaunchFiles(IntegrityProtocol.Report mods, boolean includeRuntime) throws IOException {
        var files = new TreeMap<>(mods.fingerprints());
        var arguments = ManagementFactory.getRuntimeMXBean().getInputArguments();
        var relevant = arguments.stream().filter(arg -> arg.startsWith("-javaagent:") || arg.startsWith("-agentlib:")
            || arg.startsWith("-agentpath:") || arg.startsWith("-Xrun") || arg.equals("-Xdebug")
            || arg.startsWith("-Xbootclasspath") || arg.startsWith("--patch-module")
            || arg.startsWith("-XX:OnError=") || arg.startsWith("-XX:OnOutOfMemoryError=")).toList();
        if (relevant.size() > 32) throw new IOException("Too many JVM launch options to verify");
        var launchOptions = new java.util.ArrayList<String>();
        long remaining = 512 * 1024 * 1024L;
        for (String option : relevant) {
            if (option.startsWith("-javaagent:") || option.startsWith("-agentpath:")) {
                int start = option.indexOf(':') + 1;
                int separator = option.indexOf('=', start);
                Path path = Path.of(option.substring(start, separator < 0 ? option.length() : separator)).toRealPath();
                var attributes = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                if (!attributes.isRegularFile() || attributes.size() > Math.min(256 * 1024 * 1024L, remaining)) {
                    throw new IOException("Could not verify a JVM agent file");
                }
                remaining -= attributes.size();
                String digest = hashStable(path, attributes);
                launchOptions.add(option.substring(0, start) + digest + (separator < 0 ? "" : option.substring(separator)));
            } else {
                launchOptions.add(option);
            }
        }
        files.put("bac.launch-options", digest(String.join("\n", launchOptions).getBytes(StandardCharsets.UTF_8)));
        var nativePath = arguments.stream().filter(arg -> arg.startsWith("-Djava.library.path=")).reduce((a, b) -> b);
        if (nativePath.isPresent()) {
            String configured = nativePath.get().substring("-Djava.library.path=".length());
            if (configured.isBlank() || configured.indexOf(java.io.File.pathSeparatorChar) >= 0) {
                throw new IOException("Expected one launcher native-library directory");
            }
            Path folder = Path.of(configured).toRealPath();
            try (var entries = Files.list(folder)) {
                var libraries = entries.filter(InstallationFingerprint::nativeLibrary).limit(65).toList();
                if (libraries.size() > 64) throw new IOException("Too many launcher native libraries");
                for (Path entry : libraries) {
                    String name = entry.getFileName().toString().toLowerCase(Locale.ROOT);
                    var attributes = Files.readAttributes(entry, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                    if (!attributes.isRegularFile() || !name.matches("[a-z0-9._-]{1,61}")
                            || attributes.size() > Math.min(256 * 1024 * 1024L, remaining)) {
                        throw new IOException("Could not verify the launcher's native libraries");
                    }
                    if (files.putIfAbsent("bac.native." + name, hashStable(entry, attributes)) != null) {
                        throw new IOException("Duplicate launcher native library");
                    }
                    remaining -= attributes.size();
                }
            }
        }
        if (includeRuntime) {
            for (var entry : RuntimeFingerprint.scan().entrySet()) {
                if (files.putIfAbsent(entry.getKey(), entry.getValue()) != null) throw new IOException("Duplicate BAC runtime fingerprint");
            }
        }
        if (files.size() >= IntegrityProtocol.MAX_FILES) throw new IOException("Too many files in the signed launch report");
        return new IntegrityProtocol.Report(mods.minecraft(), files);
    }

    private static boolean nativeLibrary(Path entry) {
        String name = entry.getFileName().toString().toLowerCase(Locale.ROOT);
        // JNA may extract the same library to a random filename in the launcher directory.
        // NativeModuleWatch fingerprints the content after it loads.
        if (name.matches("jna[0-9]+\\.dll")) return false;
        return name.endsWith(".dll") || name.endsWith(".so") || name.endsWith(".dylib");
    }

    static String digest(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException("SHA-256 is unavailable", failure);
        }
    }

    static String hash(Path path, long size) throws IOException {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            try (var input = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
                byte[] buffer = new byte[64 * 1024];
                long read = 0;
                int count;
                while ((count = input.read(buffer)) != -1) {
                    read += count;
                    if (read > size) throw new IOException("File changed while reading");
                    digest.update(buffer, 0, count);
                }
                if (read != size) throw new IOException("File changed while reading");
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException(failure);
        }
    }

    static String hashBounded(Path path, long limit) throws IOException {
        var attributes = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        if (!attributes.isRegularFile() || attributes.size() < 1 || attributes.size() > limit) {
            throw new IOException("A BAC runtime component is missing or outside its size budget");
        }
        return hashStable(path, attributes);
    }

    private static String hashStable(Path path, BasicFileAttributes before) throws IOException {
        String digest = hash(path, before.size());
        var after = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        if (!after.isRegularFile() || before.size() != after.size()
            || !before.lastModifiedTime().equals(after.lastModifiedTime())
            || !before.creationTime().equals(after.creationTime())
            || !java.util.Objects.equals(before.fileKey(), after.fileKey())) {
            throw new IOException("A BAC component changed during verification");
        }
        return digest;
    }
}
