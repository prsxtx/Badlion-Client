package net.lostluma.dynamic_fps.impl.fabric.service;

import org.oneclient.unified.runtime.UnifiedPlatform;

import net.lostluma.dynamic_fps.impl.fabric.Constants;
import net.lostluma.dynamic_fps.impl.fabric.util.Version;
import net.fabricmc.loader.api.ModContainer;
import net.ornithemc.osl.lifecycle.api.client.MinecraftClientEvents;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

public class FabricPlatform implements Platform {
	@Override
	public String getName() {
		return isModLoaded("quilt_loader") ? "Quilt" : "Fabric";
	}

	@Override
	public Path getCacheDir() {
		Path base = UnifiedPlatform.loader().getGameDir();
		return this.ensureDir(base.resolve(".cache").resolve(Constants.MOD_ID));
	}

	@Override
	public Path getConfigDir() {
		return UnifiedPlatform.loader().getConfigDir();
	}

	@Override
	public boolean isDevelopmentEnvironment() {
		return UnifiedPlatform.loader().isDevelopmentEnvironment();
	}

	@Override
	public boolean isModLoaded(String modId) {
		return UnifiedPlatform.loader().isModLoaded(modId);
	}

	@Override
	public Optional<Version> getModVersion(String modId) {
		Optional<ModContainer> optional = UnifiedPlatform.loader().getModContainer(modId);

		if (!optional.isPresent()) {
			return Optional.empty();
		}

		String raw = optional.get().getMetadata().getVersion().getFriendlyString();

		try {
			return Optional.of(Version.of(raw));
		} catch (Version.VersionParseException e) {
			throw new RuntimeException(e);
		}
	}

	@Override
	public void registerStartTickEvent(StartTickEvent event) {
		MinecraftClientEvents.TICK_START.register((minecraft) -> event.onStartTick());
	}

	private Path ensureDir(Path path) {
		try {
			Files.createDirectories(path);
		} catch (IOException e) {
            throw new RuntimeException("Failed to create Dynamic FPS directory.", e);
        }

		return path;
    }
}
