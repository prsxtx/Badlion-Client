package org.badlion.anticheat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;

public final class ClientStartProfiles {
    private ClientStartProfiles() {}

    public static Verification verify(Path gameDirectory, boolean required, IntegrityProtocol.Report files) throws IOException {
        return verify(gameDirectory, required, false, files);
    }

    public static Verification verify(Path gameDirectory, boolean required, boolean requireRuntime, IntegrityProtocol.Report files) throws IOException {
        Path directory = gameDirectory.resolve("config/badlion-bac-profiles");
        if (Files.notExists(directory, LinkOption.NOFOLLOW_LINKS) && !required && !requireRuntime) return new Verification(files, null);
        if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("BAC start profile folder is missing or invalid");
        }
        List<Path> profiles;
        try (var entries = Files.list(directory)) {
            profiles = entries.filter(path -> path.getFileName().toString().endsWith(".bac"))
                .limit(33).sorted().toList();
        }
        if (profiles.isEmpty() || profiles.size() > 32) throw new IOException("Expected 1 to 32 signed BAC start profiles");
        var keys = SignedStartProfile.releaseKeys();
        var policies = new ArrayList<SignedStartProfile>();
        List<List<String>> mismatches = new ArrayList<>();
        int trustedProfiles = 0;
        for (Path path : profiles) {
            if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) continue;
            SignedStartProfile policy;
            try {
                policy = SignedStartProfile.read(path, keys, System.currentTimeMillis());
            } catch (IOException invalid) {
                continue;
            }
            trustedProfiles++;
            if (policy.installation().minecraft().equals(files.minecraft())) policies.add(policy);
        }
        if (trustedProfiles == 0) throw new IOException("BAC start profile is invalid or expired");
        if (policies.isEmpty()) throw new IOException("No signed BAC start profile for Minecraft " + files.minecraft());
        var actual = InstallationFingerprint.withLaunchFiles(files);
        if (policies.stream().anyMatch(policy -> RuntimeEvidence.complete(policy.installation().fingerprints()))) {
            try {
                var runtimeFiles = new java.util.TreeMap<>(actual.fingerprints());
                var additional = RuntimeFingerprint.scan();
                if (runtimeFiles.size() + additional.size() >= IntegrityProtocol.MAX_FILES) {
                    throw new IOException("Too many files in the signed BAC runtime report");
                }
                for (var entry : additional.entrySet()) {
                    if (runtimeFiles.putIfAbsent(entry.getKey(), entry.getValue()) != null) {
                        throw new IOException("Conflicting BAC runtime fingerprint");
                    }
                }
                var measured = new IntegrityProtocol.Report(actual.minecraft(), runtimeFiles);
                for (var policy : policies) {
                    if (!RuntimeEvidence.complete(policy.installation().fingerprints())) continue;
                    var problems = differences(policy.installation(), measured);
                    if (problems.isEmpty()) return new Verification(measured, policy);
                    mismatches.add(problems);
                }
            } catch (IOException unavailable) {
                if (requireRuntime) throw new IOException("BAC cannot verify the selected Java runtime", unavailable);
            }
        }
        if (!requireRuntime) {
            for (var policy : policies) {
                if (RuntimeEvidence.present(policy.installation().fingerprints())) continue;
                var problems = differences(policy.installation(), actual);
                if (problems.isEmpty()) return new Verification(actual, policy);
                mismatches.add(problems);
            }
        }
        if (mismatches.isEmpty()) throw new IOException("No signed BAC runtime profile for Minecraft " + actual.minecraft());
        var closest = mismatches.stream().min(Comparator.comparingInt(List::size)).orElseThrow();
        throw new IOException("BAC start profile mismatch: " + String.join(", ", closest.subList(0, Math.min(closest.size(), 4))));
    }

    private static List<String> differences(IntegrityProtocol.Report expected, IntegrityProtocol.Report actual) {
        var before = expected.fingerprints();
        var after = actual.fingerprints();
        var names = new TreeSet<>(before.keySet());
        names.addAll(after.keySet());
        var problems = new ArrayList<String>();
        for (String id : names) {
            if (java.util.Objects.equals(before.get(id), after.get(id))) continue;
            if (id.equals("bac.launch-options")) problems.add("JVM launch options changed");
            else if (!before.containsKey(id)) problems.add("unexpected " + id);
            else if (!after.containsKey(id)) problems.add("missing " + id);
            else problems.add("changed " + id);
        }
        return problems;
    }

    public record Verification(IntegrityProtocol.Report report, SignedStartProfile policy) {}
}
