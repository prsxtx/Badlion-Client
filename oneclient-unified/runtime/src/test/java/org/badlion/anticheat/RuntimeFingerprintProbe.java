package org.badlion.anticheat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;

/** Standalone runtime-file regression probe and timing run, using the supplied Java executable. */
public final class RuntimeFingerprintProbe {
    public static void main(String[] args) throws IOException {
        Path fixture = Files.createTempDirectory("bac-runtime-fingerprint-");
        Path home = fixture.resolve("java");
        Path executable = home.resolve("bin/java.exe");
        Path vm = home.resolve("bin/server/jvm.dll");
        Path modules = home.resolve("lib/modules");
        Path outside = fixture.resolve("java.exe");
        try {
            Files.createDirectories(vm.getParent());
            Files.createDirectories(modules.getParent());
            Files.writeString(executable, "launcher");
            Files.writeString(vm, "virtual machine");
            Files.writeString(modules, "modules");
            Files.writeString(outside, "unmanaged launcher");
            var initial = RuntimeFingerprint.scan(home, executable, "Windows", "test");
            Files.writeString(modules, "changed modules");
            var changed = RuntimeFingerprint.scan(home, executable, "Windows", "test");
            if (!RuntimeEvidence.complete(initial)
                || initial.get(RuntimeEvidence.MODULES).equals(changed.get(RuntimeEvidence.MODULES))
                || !initial.get(RuntimeEvidence.VM_LIBRARY).equals(changed.get(RuntimeEvidence.VM_LIBRARY))) {
                throw new AssertionError("Unexpected identity after fixture change");
            }
            rejects(home, outside);
            Files.writeString(vm, "");
            rejects(home, executable);
            System.out.println("Fixture assertions passed: content change, out-of-root executable, empty component.");
        } finally {
            Files.deleteIfExists(modules);
            Files.deleteIfExists(vm);
            Files.deleteIfExists(executable);
            Files.deleteIfExists(outside);
            Files.deleteIfExists(vm.getParent());
            Files.deleteIfExists(executable.getParent());
            Files.deleteIfExists(modules.getParent());
            Files.deleteIfExists(home);
            Files.deleteIfExists(fixture);
        }

        long[] times = new long[10];
        Map<String, String> reference = RuntimeFingerprint.scan();
        if (!RuntimeEvidence.complete(reference)) throw new AssertionError("Incomplete installed Java profile");
        for (int index = 0; index < times.length; index++) {
            long start = System.nanoTime();
            var measured = RuntimeFingerprint.scan();
            times[index] = System.nanoTime() - start;
            if (!measured.equals(reference)) throw new AssertionError("Java files changed during the probe");
        }
        Arrays.sort(times);
        long bytes = Files.size(Path.of(System.getProperty("java.home"), "lib", "modules"));
        System.out.println("java,modules_bytes,warm_samples,p50_ms,p95_ms");
        System.out.printf(Locale.ROOT, "%s,%d,%d,%.3f,%.3f%n", Runtime.version(), bytes, times.length,
            (times[4] + times[5]) / 2e6, times[9] / 1e6);
    }

    private static void rejects(Path home, Path executable) throws IOException {
        try {
            RuntimeFingerprint.scan(home, executable, "Windows", "test");
        } catch (IOException expected) {
            return;
        }
        throw new AssertionError("Unexpectedly accepted a fixture outside runtime policy");
    }
}
