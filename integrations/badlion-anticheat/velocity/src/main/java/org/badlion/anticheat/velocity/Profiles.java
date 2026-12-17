package org.badlion.anticheat.velocity;

import org.badlion.anticheat.IntegrityProtocol.Report;
import org.badlion.anticheat.SignedStartProfile;
import org.badlion.anticheat.RuntimeEvidence;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.TreeMap;
import java.util.TreeSet;

final class Profiles {
    private final List<Profile> approved;
    private final Map<String, Profile> approvedByName;
    private final Set<String> revokedClients;

    Profiles(Path folder, boolean signedOnly) throws IOException {
        this(folder, signedOnly, Set.of());
    }

    Profiles(Path folder, boolean signedOnly, Set<String> revoked) throws IOException {
        this(folder, signedOnly, revoked, Set.of());
    }

    Profiles(Path folder, boolean signedOnly, Set<String> revoked, Set<String> revokedClients) throws IOException {
        this.revokedClients = Set.copyOf(revokedClients);
        Files.createDirectories(folder);
        var list = new ArrayList<Profile>();
        try (var files = Files.list(folder)) {
            var candidates = files.filter(path -> {
                String name = path.getFileName().toString();
                return (name.endsWith(".bac") || (!signedOnly && name.endsWith(".properties")))
                    && !revoked.contains(name) && Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS);
            }).limit(129).sorted().toList();
            if (candidates.size() > 128) throw new IOException("Too many approved BAC profiles");
            for (Path file : candidates) {
                String name = file.getFileName().toString();
                if (Files.size(file) > 128 * 1024) throw new IOException("BAC profile exceeds the size limit: " + name);
                if (name.endsWith(".bac")) {
                    // The signature is checked on load. The expiry is checked for each login and recheck.
                    var signed = SignedStartProfile.read(file, SignedStartProfile.releaseKeys(), 0);
                    if (!isRevoked(signed.installation())) list.add(new Profile(name, signed.installation(), signed.expiresAt(), true));
                    continue;
                }
                if (signedOnly || !name.endsWith(".properties")) continue;
                var settings = load(file);
                var hashes = new TreeMap<String, String>();
                for (String property : settings.stringPropertyNames()) {
                    if (property.startsWith("file.")) hashes.put(property.substring(5), settings.getProperty(property));
                }
                var legacy = new Report(settings.getProperty("minecraft", ""), hashes);
                if (!isRevoked(legacy)) list.add(new Profile(name, legacy, Long.MAX_VALUE, false));
            }
        }
        approved = List.copyOf(list);
        approvedByName = approved.stream().collect(Collectors.toUnmodifiableMap(Profile::name, Function.identity()));
    }

    Match compare(Report actual) {
        if (isRevoked(actual)) return new Match("Client release withdrawn", List.of("Minecraft " + actual.minecraft()));
        var files = new TreeMap<>(actual.fingerprints());
        files.remove(SignedStartProfile.NATIVE_OBSERVATION);
        var installation = new Report(actual.minecraft(), files);
        long now = System.currentTimeMillis();
        return approved.stream()
            .filter(profile -> profile.expiresAt > now && profile.report.minecraft().equals(actual.minecraft()))
            .map(profile -> new Match(profile.name, differences(profile.report, installation), profile.expiresAt, profile))
            .min(Comparator.<Match>comparingInt(match -> match.differences.size())
                .thenComparing(match -> !match.approval.signed)
                .thenComparing(Comparator.comparingLong(Match::expiresAt).reversed()))
            .orElseGet(() -> {
                boolean known = approved.stream().anyMatch(profile -> profile.report.minecraft().equals(actual.minecraft()));
                return new Match(known ? "Approved profiles expired" : "No approved profile",
                    List.of("Minecraft " + actual.minecraft()));
            });
    }

    private boolean isRevoked(Report report) {
        String client = report.fingerprints().get("oneclient_unified");
        return client != null && revokedClients.contains(client);
    }

    boolean stillApproves(Profile profile) {
        if (profile == null) return false;
        var current = approvedByName.get(profile.name());
        return current == profile || profile.equals(current);
    }

    private static List<String> differences(Report expected, Report actual) {
        var keys = new TreeSet<>(expected.fingerprints().keySet());
        keys.addAll(actual.fingerprints().keySet());
        var differences = new ArrayList<String>();
        for (String key : keys) {
            String before = expected.fingerprints().get(key);
            String after = actual.fingerprints().get(key);
            if (java.util.Objects.equals(before, after)) continue;
            String kind = key.equals("bac.launch-options") ? "JVM launch options" : key.startsWith("bac.native.")
                ? "native library" : key.startsWith("bac.runtime.") ? "Java runtime component" : "JAR";
            if (before == null) differences.add("Additional " + kind + " " + key + " (" + after + ")");
            else if (after == null) differences.add("Missing " + kind + " " + key + " (expected " + before + ")");
            else differences.add("Changed " + kind + " " + key + " (expected " + before + ", received " + after + ")");
        }
        return List.copyOf(differences);
    }

    static Properties load(Path file) throws IOException {
        var settings = new Properties();
        try (var in = Files.newInputStream(file)) {
            settings.load(in);
        }
        return settings;
    }

    record Profile(String name, Report report, long expiresAt, boolean signed) {
        boolean hasRuntimeCoverage() {
            return signed && RuntimeEvidence.complete(report.fingerprints());
        }
    }

    record Match(String profile, List<String> differences, long expiresAt, Profile approval) {
        Match(String profile, List<String> differences) {
            this(profile, differences, 0, null);
        }

        boolean accepted() {
            return differences.isEmpty();
        }
    }
}
