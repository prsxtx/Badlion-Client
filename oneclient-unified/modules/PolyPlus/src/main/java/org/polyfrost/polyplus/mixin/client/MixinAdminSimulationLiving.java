/* Native field access for the Minecraft Agent simulation port, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.mixin.client;
import org.polyfrost.polyplus.client.admin.simulation.NativeLivingSimulationAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
//? if > 1.8.9 {
import net.minecraft.world.entity.LivingEntity;
//?} else {
/*import net.minecraft.entity.living.LivingEntity;
*///?}
@Mixin(LivingEntity.class)
public interface MixinAdminSimulationLiving extends NativeLivingSimulationAccess {
    //? if > 1.8.9 {
    @Accessor("noJumpDelay") int badlion$jumpDelay();
    @Accessor("noJumpDelay") void badlion$jumpDelay(int delay);
    //?} else {
    /*@Accessor("jumpingCooldown") int badlion$jumpDelay();
    @Accessor("jumpingCooldown") void badlion$jumpDelay(int delay);
    *///?}
}
