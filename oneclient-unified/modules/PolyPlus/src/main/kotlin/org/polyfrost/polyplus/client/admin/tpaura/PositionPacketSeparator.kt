/* PositionPacketSeparator from LiquidBounce 0.43.0, CCBlueX.
 * SPDX-License-Identifier: GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin.tpaura

import net.minecraft.network.Connection
import org.badlion.client.AdminFeatures
import org.polyfrost.polyplus.client.admin.AdminScaffold
import org.polyfrost.polyplus.client.admin.AdminTpAura
//? if >= 26.3 {
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket
//?}

/** Applied to the final outgoing packet, including packets sent by the teleporter itself. */
object PositionPacketSeparator {
    private var identity: Connection?=null
    private var positionSinceTickEnd=false
    private var privateMovement=false
    @JvmStatic fun beforeSend(connection: Connection,packet: Any) {
        //? if >= 26.3 {
        if(identity!==connection){identity=connection;positionSinceTickEnd=false;privateMovement=false}
        when(packet) {
            is ServerboundClientTickEndPacket->{positionSinceTickEnd=false;privateMovement=false}
            // Native wire type decides this; mutating hasPosition on Rot would not change its codec.
            is ServerboundMovePlayerPacket.Pos,is ServerboundMovePlayerPacket.PosRot->{
                val managed=privateMovement||AdminTpAura.visible()||AdminScaffold.active()
                if(positionSinceTickEnd&&managed&&AdminFeatures.enabled())connection.send(ServerboundClientTickEndPacket.INSTANCE)
                privateMovement=managed;positionSinceTickEnd=true
            }
        }
        //?}
    }
}
