package org.polyfrost.polyplus.mixin.client.access;

//? if >= 1.21.10 {
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ItemStackRenderState.class)
public interface TitansItemStateAccessor {
    @Accessor("layers") ItemStackRenderState.LayerRenderState[] badlion$layers();
    @Accessor("activeLayerCount") int badlion$activeLayers();
    @Accessor("activeLayerCount") void badlion$activeLayers(int count);
}
//?}
