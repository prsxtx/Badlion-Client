package org.polyfrost.polyplus.mixin.client.cosmetics;

//? if >= 1.21.10 {
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.polyfrost.polyplus.client.titans.TitansItemRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemModelResolver.class)
public class MixinTitansItemResolver {
    @Inject(method = "appendItemLayers", at = @At("RETURN"))
    private void badlion$cosmeticItem(ItemStackRenderState output, ItemStack stack, ItemDisplayContext context, Level level, ItemOwner owner, int seed, CallbackInfo ci) {
        TitansItemRenderer.apply(output, stack, context, owner);
    }
}
//?}
