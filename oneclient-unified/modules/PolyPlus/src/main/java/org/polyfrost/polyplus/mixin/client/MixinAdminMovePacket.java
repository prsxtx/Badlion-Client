package org.polyfrost.polyplus.mixin.client;
import org.polyfrost.polyplus.client.admin.backtrack.AdminEntityIdAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
//? if > 1.8.9 {
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
//?} else {
/*import net.minecraft.network.packet.s2c.play.EntityMoveS2CPacket;
*///?}
//? if > 1.8.9 {
@Mixin(ClientboundMoveEntityPacket.class)
//?} else {
/*@Mixin(EntityMoveS2CPacket.class)
*///?}
public interface MixinAdminMovePacket extends AdminEntityIdAccess {
    //? if > 1.8.9 {
    @Accessor("entityId") int badlion$entityId();
    //?} else {
    /*@Accessor("id") int badlion$entityId();
    *///?}
}
