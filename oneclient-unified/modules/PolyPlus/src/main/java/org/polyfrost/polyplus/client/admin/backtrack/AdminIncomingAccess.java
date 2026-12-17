package org.polyfrost.polyplus.client.admin.backtrack;
import io.netty.channel.ChannelHandlerContext;
//? if > 1.8.9 {
import net.minecraft.network.protocol.Packet;
//?} else {
/*import net.minecraft.network.packet.Packet;
*///?}
public interface AdminIncomingAccess { void badlion$dispatchIncoming(ChannelHandlerContext context, Packet<?> packet); }
