package org.polyfrost.polyplus.mixin.client;

import org.polyfrost.polyplus.client.admin.AdminBeds;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//? if > 1.8.9 {
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
@Mixin(LevelChunk.class)
//?} else {
/*import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.util.math.BlockPos;
import net.minecraft.block.state.BlockState;
@Mixin(WorldChunk.class)
*///?}
public class MixinAdminBedChunks {
    //? if > 1.8.9 {
    @Shadow @Final Level level;
    //?} else {
    /*@Shadow @Final private World world;
    *///?}
    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void badlion$bedUpdate(BlockPos pos, BlockState state,
        //? if >= 1.21.10
        int flags,
        //? if = 1.21.1
        //boolean moving,
        CallbackInfoReturnable<BlockState> ci) {
        //? if > 1.8.9
        AdminBeds.invalidate(level, pos.getX() >> 4, pos.getZ() >> 4);
        //? if = 1.8.9
        //AdminBeds.invalidate(world, pos.getX() >> 4, pos.getZ() >> 4);
    }
}
