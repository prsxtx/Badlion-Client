/* TeleportManager movement rewrite, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.mixin.client;
import net.minecraft.network.Connection;
import org.polyfrost.polyplus.client.admin.AdminTpAura;
import org.polyfrost.polyplus.client.admin.AdminScaffold;
import org.polyfrost.polyplus.client.admin.tpaura.PositionPacketSeparator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
//? if > 1.8.9 {
import net.minecraft.network.protocol.Packet;
//?} else {
/*import net.minecraft.network.packet.Packet;
*///?}
@Mixin(Connection.class)
public class MixinAdminNavigationPackets {
    //? if > 1.8.9 {
    @WrapMethod(method="send(Lnet/minecraft/network/protocol/Packet;)V")
    //?} else {
    /*@WrapMethod(method="send(Lnet/minecraft/network/packet/Packet;)V")
    *///?}
    private void badlion$route(Packet<?> packet,Operation<Void> original) {
        Packet<?> result=(Packet<?>)AdminScaffold.rewrite(AdminTpAura.rewrite(packet));
        if(AdminScaffold.buffer((Connection)(Object)this,result))return;
        PositionPacketSeparator.beforeSend((Connection)(Object)this,result);
        original.call(result);
    }
}
