package net.minecraftforge.fml.relauncher;

import org.oneclient.unified.runtime.UnifiedPlatform;


public class FMLInjectionData {
    public static Object[] data() {
        return new Object[]{"11", "15", "1", "2318", "1.8.9", "9.19", UnifiedPlatform.loader().getGameDir().toFile(), null};
    }
}
