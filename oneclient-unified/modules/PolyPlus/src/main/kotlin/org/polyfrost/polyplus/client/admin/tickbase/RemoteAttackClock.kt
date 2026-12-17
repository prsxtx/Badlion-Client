/* CombatManager remote cooldown observation from LiquidBounce, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin.tickbase

import org.polyfrost.polyplus.client.admin.combat.AdminCombatClock
import org.polyfrost.polyplus.client.admin.combat.CombatPlatform
import net.minecraft.client.Minecraft
//? if > 1.8.9 {
import net.minecraft.world.entity.player.Player
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.item.ItemStack
import net.minecraft.network.protocol.game.*
//?} else {
/*import net.minecraft.entity.living.player.PlayerEntity as Player
*///?}

internal class RemoteAttackClock {
    private val resetTimes=HashMap<Int,Long>()
    fun clear() {resetTimes.clear()}
    fun received(packet: Any) {
        //? if > 1.8.9 {
        val now=System.nanoTime();val mc=Minecraft.getInstance();val world=mc.level
        val action: (() -> Unit)?=when(packet) {
            //? if >= 26.3 {
            is ClientboundSwingAnimationPacket -> ({resetTimes[packet.entityId()]=now})
            //?} else {
            /*is ClientboundAnimatePacket -> if(packet.action==0||packet.action==3)({resetTimes[packet.id]=now}) else null
            *///?}
            is ClientboundSetEquipmentPacket -> ({
                val entity=world?.getEntity(packet.entity) as? LivingEntity
                val item=packet.slots.firstOrNull {it.first==EquipmentSlot.MAINHAND}?.second
                if(entity!=null&&item!=null&&!ItemStack.isSameItem(entity.mainHandItem,item))resetTimes[packet.entity]=now
            })
            is ClientboundRemoveEntitiesPacket -> ({packet.entityIds.forEach {resetTimes.remove(it)}})
            else->null
        }
        if(action!=null)mc.execute {if(mc.level===world)action()}
        //?}
    }
    fun progress(player: Player,ticks: Double,ping: Int): Float? {
        //? if > 1.8.9 {
        val time=resetTimes[player.id]?:return null
        val millis=(System.nanoTime()-time)/1_000_000.0+ping/2.0
        val server=(millis/50+ticks)*AdminCombatClock.clock.tickSpeed(CombatPlatform.tickRate())
        return ((server+.5)/player.currentItemAttackStrengthDelay).toFloat()
        //?} else {
        /*return null
        *///?}
    }
}
