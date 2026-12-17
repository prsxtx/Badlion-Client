package org.polyfrost.polyplus.mixin.client;
import org.polyfrost.polyplus.client.admin.scaffold.NativeBlockPlacementAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
//? if > 1.8.9 {
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
@Mixin(BlockItem.class)
public interface MixinAdminBlockPlacement extends NativeBlockPlacementAccess {
    @Override @Invoker("getPlacementState") BlockState badlion$placementState(BlockPlaceContext context);
}
//?} else {
/*import net.minecraft.item.BlockItem;
@Mixin(BlockItem.class)
public interface MixinAdminBlockPlacement extends NativeBlockPlacementAccess {}
*///?}
