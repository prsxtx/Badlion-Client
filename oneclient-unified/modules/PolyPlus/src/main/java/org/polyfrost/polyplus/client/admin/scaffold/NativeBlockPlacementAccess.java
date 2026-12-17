package org.polyfrost.polyplus.client.admin.scaffold;
//? if > 1.8.9 {
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
public interface NativeBlockPlacementAccess {BlockState badlion$placementState(BlockPlaceContext context);}
//?} else {
/*public interface NativeBlockPlacementAccess {}
*///?}
