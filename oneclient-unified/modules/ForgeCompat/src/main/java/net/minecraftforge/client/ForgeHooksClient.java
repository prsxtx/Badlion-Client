package net.minecraftforge.client;

import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraftforge.client.event.FOVUpdateEvent;
import net.minecraftforge.common.MinecraftForge;

public final class ForgeHooksClient {
    public static float getOffsetFOV(PlayerEntity player, float original) {
        FOVUpdateEvent event = new FOVUpdateEvent(player, original);
        MinecraftForge.EVENT_BUS.post(event);
        return event.newfov;
    }
}
