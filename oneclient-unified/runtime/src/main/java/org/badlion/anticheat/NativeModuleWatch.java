package org.badlion.anticheat;

import java.lang.management.ManagementFactory;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import javax.management.JMException;
import javax.management.ObjectName;

/** Observes Windows DLLs reported by the running JVM and reports a digest of newly loaded paths. */
public final class NativeModuleWatch {
    private static final long MAX_SNAPSHOT_BYTES = 1024L * 1024 * 1024;
    private WeakReference<Object> connection = new WeakReference<>(null);
    private Set<String> initialModules;
    private final HashMap<Path, CachedFile> hashes = new HashMap<>();

    public synchronized Set<String> approvedDllDraft() {
        return Set.copyOf(snapshot().fingerprints());
    }

    /** Compares the first and later snapshots to the same signed reference. */
    public synchronized IntegrityProtocol.Report inspect(SignedStartProfile policy, IntegrityProtocol.Report files, boolean kernelObservedDlls) {
        if (!windows()) return files;
        ModuleSnapshot current = snapshot();
        var unexpected = new TreeSet<>(current.fingerprints());
        unexpected.removeAll(policy.approvedDlls());
        if (current.incomplete()) unexpected.add("incomplete-windows-module-snapshot");
        if (kernelObservedDlls) unexpected.add("windows-driver-reported-image-load");
        return appendObservation(files, unexpected);
    }

    public synchronized IntegrityProtocol.Report inspect(Object session, IntegrityProtocol.Report files) {
        if (!windows()) return files;
        var modules = loadedModules();
        if (modules.isEmpty()) return files;
        if (connection.get() != session || initialModules == null) {
            connection = new WeakReference<>(session);
            initialModules = Set.copyOf(modules);
            return files;
        }
        modules.removeAll(initialModules);
        return appendObservation(files, modules);
    }

    private IntegrityProtocol.Report appendObservation(IntegrityProtocol.Report report, Set<String> values) {
        if (values.isEmpty() || report.fingerprints().size() == IntegrityProtocol.MAX_FILES) return report;
        var fingerprints = new TreeMap<>(report.fingerprints());
        var digest = InstallationFingerprint.digest(String.join("\n", values).getBytes(StandardCharsets.UTF_8));
        fingerprints.put(SignedStartProfile.NATIVE_OBSERVATION, digest);
        return new IntegrityProtocol.Report(report.minecraft(), fingerprints);
    }

    private ModuleSnapshot snapshot() {
        if (!windows()) return new ModuleSnapshot(Set.of(), false);
        var modules = loadedModules();
        var result = new TreeSet<String>();
        var active = new HashMap<Path, CachedFile>();
        long remaining = MAX_SNAPSHOT_BYTES;
        boolean incomplete = modules.isEmpty() || modules.size() > 512;
        for (String module : modules.stream().limit(512).toList()) {
            try {
                Path path = Path.of(module).toRealPath();
                var before = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                if (!before.isRegularFile() || before.size() > 256L * 1024 * 1024) {
                    incomplete = true;
                    continue;
                }
                CachedFile cached = hashes.get(path);
                if (cached == null || !sameFile(cached.attributes(), before)) {
                    if (before.size() > remaining) {
                        incomplete = true;
                        continue;
                    }
                    remaining -= before.size();
                    String digest = InstallationFingerprint.hash(path, before.size());
                    var after = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                    if (!sameFile(before, after)) {
                        incomplete = true;
                        continue;
                    }
                    cached = new CachedFile(after, digest);
                }
                active.put(path, cached);
                result.add(cached.sha256());
            } catch (IOException | IllegalArgumentException | SecurityException unavailable) {
                incomplete = true;
            }
        }
        hashes.clear();
        hashes.putAll(active);
        return new ModuleSnapshot(result, incomplete);
    }

    private static boolean sameFile(BasicFileAttributes previous, BasicFileAttributes current) {
        return previous.size() == current.size() && previous.lastModifiedTime().equals(current.lastModifiedTime())
            && java.util.Objects.equals(previous.fileKey(), current.fileKey());
    }

    private static boolean windows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }

    private static TreeSet<String> loadedModules() {
        var modules = new TreeSet<String>();
        try {
            var diagnostics = ManagementFactory.getPlatformMBeanServer();
            var name = new ObjectName("com.sun.management:type=DiagnosticCommand");
            Object value = diagnostics.invoke(name, "vmDynlibs", new Object[0], new String[0]);
            if (!(value instanceof String text)) return modules;
            text.lines().forEach(line -> {
                int separator = line.indexOf('\t');
                if (separator < 0) return;
                String path = line.substring(separator + 1).strip().toLowerCase(Locale.ROOT);
                if (path.endsWith(".dll")) modules.add(path);
            });
        } catch (JMException | SecurityException unavailable) { /* JVM diagnostics are optional. */ }
        return modules;
    }

    private record CachedFile(BasicFileAttributes attributes, String sha256) {}
    private record ModuleSnapshot(Set<String> fingerprints, boolean incomplete) {}
}
