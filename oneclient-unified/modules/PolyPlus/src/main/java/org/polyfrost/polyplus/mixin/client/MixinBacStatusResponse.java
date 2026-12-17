package org.polyfrost.polyplus.mixin.client;

import org.badlion.anticheat.ServerListProtocol;
import org.objectweb.asm.Opcodes;
import org.polyfrost.polyplus.client.serverapi.BacServerStatusAccess;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

//? if > 1.8.9 {
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.protocol.status.ClientboundStatusResponsePacket;

@Mixin(targets = "net.minecraft.client.multiplayer.ServerStatusPinger$1")
public abstract class MixinBacStatusResponse {
    @Shadow @Final private ServerData val$data;

    @Inject(method = "handleStatusResponse", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
        target = "Lnet/minecraft/client/multiplayer/ServerData;motd:Lnet/minecraft/network/chat/Component;",
        shift = At.Shift.AFTER))
    private void polyplus$recordBacStatus(ClientboundStatusResponsePacket packet, CallbackInfo ci) {
        boolean advertised = ServerListProtocol.BAC_STATUS.equals(packet.status().description().getStyle().getInsertion());
        ((BacServerStatusAccess) val$data).polyplus$setBacMotd(advertised ? val$data.motd : null);
    }
}
//?} else {
/*import net.minecraft.client.options.ServerListEntry;
import net.minecraft.network.packet.s2c.query.ServerStatusS2CPacket;

@Mixin(targets = "net.minecraft.client.network.MultiplayerServerListPinger$64990657")
public abstract class MixinBacStatusResponse {
    @Shadow @Final private ServerListEntry server;

    @Inject(method = "handleServerStatus", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD, ordinal = 0,
        target = "Lnet/minecraft/client/options/ServerListEntry;motd:Ljava/lang/String;", shift = At.Shift.AFTER))
    private void polyplus$recordBacStatus(ServerStatusS2CPacket packet, CallbackInfo ci) {
        var description = packet.getServerStatus().getDescription();
        boolean advertised = ServerListProtocol.BAC_STATUS.equals(description.getStyle().getInsertion());
        ((BacServerStatusAccess) server).polyplus$setBacMotd(advertised ? server.motd : null);
    }
}
*///?}
