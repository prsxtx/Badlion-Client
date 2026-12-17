package org.badlion.anticheat;

import java.util.Map;
import java.util.Set;

/** Names reserved for the optional, statically measured Java installation. */
public final class RuntimeEvidence {
    public static final String VERSION = "bac.runtime.version";
    public static final String EXECUTABLE = "bac.runtime.executable";
    public static final String VM_LIBRARY = "bac.runtime.vm-library";
    public static final String MODULES = "bac.runtime.modules";
    private static final String PREFIX = "bac.runtime.";
    private static final Set<String> REQUIRED = Set.of(VERSION, EXECUTABLE, VM_LIBRARY, MODULES);

    private RuntimeEvidence() {}

    public static boolean present(Map<String, String> files) {
        return files.keySet().stream().anyMatch(name -> name.startsWith(PREFIX));
    }

    public static boolean complete(Map<String, String> files) {
        return files.keySet().containsAll(REQUIRED)
            && files.keySet().stream().filter(name -> name.startsWith(PREFIX)).allMatch(REQUIRED::contains);
    }
}
