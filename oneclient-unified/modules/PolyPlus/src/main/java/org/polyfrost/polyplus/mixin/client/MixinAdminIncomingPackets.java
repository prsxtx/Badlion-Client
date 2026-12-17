package org.polyfrost.polyplus.mixin.client;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import org.polyfrost.polyplus.client.admin.AdminBacktrack;
import org.polyfrost.polyplus.client.admin.AdminTpAura;
import org.polyfrost.polyplus.client.admin.timing.AdminTimer;
import org.polyfrost.polyplus.client.admin.backtrack.AdminIncomingAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if > 1.8.9 {
import net.minecraft.network.protocol.Packet;
//?} else {
/*import net.minecraft.network.packet.Packet;
*///?}

/** Queue before the ordinary incoming-packet event; dispatch once on the client thread. */
@Mixin(value=Connection.class,priority=1100)
public abstract class MixinAdminIncomingPackets implements AdminIncomingAccess {
    @Invoker("channelRead0") public abstract void badlion$dispatchIncoming(ChannelHandlerContext context,Packet<?> packet);
    //? if > 1.8.9 {
    @Inject(method="channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V",at=@At("HEAD"),cancellable=true)
    //?} else {
    /*@Inject(method="channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/packet/Packet;)V",at=@At("HEAD"),cancellable=true)
    *///?}
    private void badlion$backtrack(ChannelHandlerContext context,Packet<?> packet,CallbackInfo ci) {
        if(!AdminBacktrack.isReplaying()){AdminTimer.incoming(packet);AdminTpAura.received(packet);}
        if(AdminBacktrack.receive(context,(Connection)(Object)this,packet))ci.cancel();
    }
}
