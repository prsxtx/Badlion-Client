package net.minecraftforge.client.event;

import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraftforge.fml.common.eventhandler.Event;

/** Compatibility contract for Forge 1.8.9 field-of-view listeners. */
public final class FOVUpdateEvent extends Event {
    public final PlayerEntity entity;
    public final float fov;
    public float newfov;

    public FOVUpdateEvent(PlayerEntity player, float original) {
        entity = player;
        fov = original;
        newfov = original;
    }
}
