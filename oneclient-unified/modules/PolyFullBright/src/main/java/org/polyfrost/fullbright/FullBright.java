package org.polyfrost.fullbright;

import net.fabricmc.api.ModInitializer;

import org.polyfrost.fullbright.config.FullBrightConfig;
import org.oneclient.unified.runtime.UnifiedPlatform;

public class FullBright implements ModInitializer {
    public static final String ID = "@MOD_ID@";
    public static final String NAME = "@MOD_NAME@";
    public static final String VERSION = "@MOD_VERSION@";

    public static final FullBright INSTANCE = new FullBright();
    public static FullBrightConfig config;

    @Override
    public void onInitialize() {
        init();
    }

    public void init() {
        // The launcher can also install Gamma Utils. Keep one brightness control owner.
        if (UnifiedPlatform.loader().isModLoaded("gammautils")) return;
        config = new FullBrightConfig();
    }
}
