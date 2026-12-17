package org.badlion.anticheat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;

/** Measures only the running JVM's executable and fixed files from its own runtime image. */
final class RuntimeFingerprint {
    private static final long FILE_LIMIT = 256L * 1024 * 1024;
    private static final long VM_LIMIT = 128L * 1024 * 1024;

    private RuntimeFingerprint() {}

    static Map<String, String> scan() throws IOException {
        Path home = Path.of(System.getProperty("java.home")).toRealPath();
        Path executable = ProcessHandle.current().info().command().map(Path::of)
            .orElseThrow(() -> new IOException("BAC cannot identify the runtime executable"));
        return scan(home, executable, System.getProperty("os.name", ""), Runtime.version().toString());
    }

    static Map<String, String> scan(Path home, Path executable, String osName, String version) throws IOException {
        String os = osName.toLowerCase(Locale.ROOT);
        boolean windows = os.startsWith("windows");
        String library = windows ? "bin/server/jvm.dll" : os.startsWith("mac") ? "lib/server/libjvm.dylib" : "lib/server/libjvm.so";
        Path root = home.toRealPath();
        Path process = executable.toRealPath();
        Path bin = root.resolve("bin");
        String name = process.getFileName().toString().toLowerCase(Locale.ROOT);
        if (!bin.equals(process.getParent()) || !(windows ? name.equals("java.exe") || name.equals("javaw.exe") : name.equals("java"))) {
            throw new IOException("The running Java executable is outside its expected runtime");
        }
        return Map.of(
            RuntimeEvidence.VERSION, InstallationFingerprint.digest(version.getBytes(StandardCharsets.UTF_8)),
            RuntimeEvidence.EXECUTABLE, InstallationFingerprint.hashBounded(process, VM_LIMIT),
            RuntimeEvidence.VM_LIBRARY, InstallationFingerprint.hashBounded(runtimeFile(root, library), VM_LIMIT),
            RuntimeEvidence.MODULES, InstallationFingerprint.hashBounded(runtimeFile(root, "lib/modules"), FILE_LIMIT));
    }

    private static Path runtimeFile(Path root, String relative) throws IOException {
        Path path = root.resolve(relative).toRealPath();
        if (!path.startsWith(root)) throw new IOException("A Java runtime component resolves outside its installation");
        return path;
    }
}
