/* ModuleTickBase native lifecycle, LiquidBounce 0.43.0, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin

import net.minecraft.client.Minecraft
import org.badlion.client.AdminFeatures
import org.polyfrost.polyplus.client.PolyPlusConfig
import org.polyfrost.polyplus.client.admin.tickbase.*
import org.polyfrost.polyplus.client.admin.timing.AdminTimer
import org.polyfrost.polyplus.client.utils.ClientPlatform
//? if > 1.8.9 {
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket
//?} else {
/*import net.minecraft.network.packet.s2c.play.PlayerMoveS2CPacket as ClientboundPlayerPositionPacket
*///?}

object TickBaseOptions {
    private val options=AdminJsonOptions(TickBaseSettings::class.java,::TickBaseSettings,TickBaseSettings::validate,
        {PolyPlusConfig.adminTickBaseJson},{PolyPlusConfig.adminTickBaseJson=it})
    fun snapshot()=options.snapshot()
    fun draft()=options.draft()
    fun save(value: TickBaseSettings)=options.save(value)
}

object AdminTickBase: AdminTimer.Participant {
    @Volatile var enabled=false;private set
    private var initialized=false
    internal var aura: TickBaseAura?=null
    internal val engine=TickBaseEngine(AdminTimer.ledger,::active)
    private val cooldowns=RemoteAttackClock()
    private var cached: TickBaseForecast?=null
    private var tickContext: TickBaseNativeContext?=null
    fun initialize() {if(!initialized){initialized=true;AdminTimer.participant=this}}
    fun active()=enabled&&AdminFeatures.enabled("tickbase")
    fun setEnabled(value: Boolean) {reset();enabled=value&&AdminFeatures.enabled("tickbase")}
    fun reset() {enabled=false;engine.reset();cached=null;tickContext=null;cooldowns.clear();TickBaseVisuals.reset();AdminTimer.reset()}
    override fun running()=enabled
    override fun revoked() {reset()}
    override fun worldChanged() {engine.reset();cached=null;tickContext=null;cooldowns.clear();TickBaseVisuals.reset()}
    private fun context()=TickBaseNativeContext(TickBaseOptions.snapshot(),AdminTimer.ledger,cached,aura,cooldowns)
    override fun beforePackets() {
        AdminBacktrack.startTick()
        engine.packetPhase(TickBaseOptions.snapshot(),context())
    }
    override fun resumeTick() {tickContext=context();engine.resume(TickBaseOptions.snapshot(),tickContext!!)}
    override fun tick() {engine.tick(TickBaseOptions.snapshot(),tickContext?:context());tickContext=null}
    override fun beforePlayerTick() {cached=TickBaseForecast.local()}
    override fun afterPlayerTick() {TickBaseVisuals.afterTick()}
    override fun received(packet: Any) {
        if(!active())return
        cooldowns.received(packet)
        if(packet is ClientboundPlayerPositionPacket&&TickBaseOptions.snapshot().resetBalanceOnFlag) {
            val world=org.polyfrost.polyplus.client.admin.inventory.AutoToolPlatform.world()
            ClientPlatform.runOnMain {if(active()&&org.polyfrost.polyplus.client.admin.inventory.AutoToolPlatform.world()===world)AdminTimer.ledger.resetBalance()}
        }
    }
}
