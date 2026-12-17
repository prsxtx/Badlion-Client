package org.polyfrost.polyplus.mixin.client;

import org.polyfrost.polyplus.client.serverapi.BacServerStatusAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

//? if > 1.8.9 {
import net.minecraft.client.multiplayer.ServerData;

@Mixin(ServerData.class)
//?} else {
/*import net.minecraft.client.options.ServerListEntry;

@Mixin(ServerListEntry.class)
*///?}
public abstract class MixinBacServerData implements BacServerStatusAccess {
    @Unique private volatile Object polyplus$bacMotd;

    @Override
    public Object polyplus$bacMotd() {
        return polyplus$bacMotd;
    }

    @Override
    public void polyplus$setBacMotd(Object motd) {
        polyplus$bacMotd = motd;
    }
}
