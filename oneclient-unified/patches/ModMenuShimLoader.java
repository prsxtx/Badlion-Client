package org.polyfrost.oneconfig.internal.compat;

import org.oneclient.unified.runtime.UnifiedPlatform;

//? fabric {
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Preserves OneConfig's conditional Mod Menu API compatibility without nesting a JAR. */
public final class ModMenuShimLoader {
    private static final Logger LOGGER = LogManager.getLogger("OneConfig/ModMenuShim");
    private static final String SHIM_PREFIX = "META-INF/oneclient-unified/modmenu-shim/";
    private static final String LEGACY_RESOURCE = "META-INF/oneconfig/modmenu-api-shim.jar";
    private static final String SHIM_ENTRYPOINT = "org.polyfrost.oneconfig.internal.compat.ModMenuApiCompat";
    private static boolean loaded;

    private ModMenuShimLoader() {}

    public static void enable() {
        if (loaded || CompatLoader.INSTANCE.hasMod("modmenu")) return;
        loaded = true;
        try {
            Path shimPath = prepareShim();
            FabricLauncherBase.getLauncher().addToClassPath(shimPath);
            Class<?> compatClass = FabricLauncherBase.getLauncher().loadIntoTarget(SHIM_ENTRYPOINT);
            compatClass.getMethod("enable").invoke(null);
        } catch (Throwable throwable) {
            LOGGER.warn("Failed to load Mod Menu API shim", throwable);
        }
    }

    private static Path prepareShim() throws Exception {
        Path parent = UnifiedPlatform.loader().getGameDir().resolve(".oneconfig");
        Files.createDirectories(parent);
        ClassLoader resources = ModMenuShimLoader.class.getClassLoader();
        try (InputStream index = resources.getResourceAsStream(SHIM_PREFIX + "index.txt")) {
            if (index == null) {
                // Keep upstream's individual development builds usable before final integration.
                Path legacy = parent.resolve("modmenu-api-shim.jar");
                try (InputStream stream = resources.getResourceAsStream(LEGACY_RESOURCE)) {
                    if (stream == null) throw new IllegalStateException("Missing Mod Menu compatibility resources");
                    Files.copy(stream, legacy, StandardCopyOption.REPLACE_EXISTING);
                }
                return legacy;
            }
            Path directory = parent.resolve("unified-modmenu-shim").toAbsolutePath().normalize();
            Files.createDirectories(directory);
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(index, StandardCharsets.UTF_8))) {
                for (String name; (name = reader.readLine()) != null;) {
                    if (name.isBlank()) continue;
                    Path destination = directory.resolve(name).normalize();
                    if (!destination.startsWith(directory)) throw new IllegalStateException("Invalid shim resource path");
                    Files.createDirectories(destination.getParent());
                    try (InputStream stream = resources.getResourceAsStream(SHIM_PREFIX + name)) {
                        if (stream == null) throw new IllegalStateException("Missing shim class " + name);
                        Files.copy(stream, destination, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
            return directory;
        }
    }
}
//?}
