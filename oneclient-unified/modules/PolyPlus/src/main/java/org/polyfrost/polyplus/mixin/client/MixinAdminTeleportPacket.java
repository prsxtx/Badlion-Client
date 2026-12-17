package org.polyfrost.polyplus.mixin.client;
import org.polyfrost.polyplus.client.admin.backtrack.AdminEntityIdAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
//? if > 1.8.9 {
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
@Mixin(ClientboundTeleportEntityPacket.class)
//?} else {
/*import net.minecraft.network.packet.s2c.play.EntityTeleportS2CPacket;
@Mixin(EntityTeleportS2CPacket.class)
*///?}
public interface MixinAdminTeleportPacket extends AdminEntityIdAccess {
    @Accessor("id") int badlion$entityId();
}
