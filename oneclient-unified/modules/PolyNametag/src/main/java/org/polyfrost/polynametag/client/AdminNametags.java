package org.polyfrost.polynametag.client;

import org.badlion.client.AdminFeatures;
//? if > 1.8.9 {
import net.minecraft.world.entity.player.Player;
//?} else {
/*import net.minecraft.entity.living.player.PlayerEntity;
*///?}

public final class AdminNametags {
    private AdminNametags() {}
    public static boolean allowed(Object entity) {
        //? if > 1.8.9 {
        return entity instanceof Player && entity != NametagRenderer.currentPlayer() && AdminFeatures.enabled();
        //?} else {
        /*return entity instanceof PlayerEntity && entity != NametagRenderer.currentPlayer() && AdminFeatures.enabled();
        *///?}
    }
}
