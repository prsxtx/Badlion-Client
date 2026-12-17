/* LiquidBounce 0.43.0 visual module lifecycle adapter. CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin

import org.badlion.client.AdminFeatures
import org.polyfrost.polyplus.client.PolyPlusConfig
import org.polyfrost.polyplus.client.admin.visual.*

object ChamsOptions {
    private val options=AdminJsonOptions(ChamsSettings::class.java,::ChamsSettings,ChamsSettings::validate,{PolyPlusConfig.adminChamsJson},{PolyPlusConfig.adminChamsJson=it})
    fun snapshot()=options.snapshot()
    fun draft()=options.draft()
    fun save(value: ChamsSettings)=options.save(value)
}
object EspOptions {
    private val options=AdminJsonOptions(EspSettings::class.java,::EspSettings,EspSettings::validate,{PolyPlusConfig.adminEspJson},{PolyPlusConfig.adminEspJson=it})
    fun snapshot()=options.snapshot()
    fun draft()=options.draft()
    fun save(value: EspSettings)=options.save(value)
}
object AdminChams {
    var enabled=false;private set
    fun active()=enabled&&AdminFeatures.enabled("chams")
    fun setEnabled(value: Boolean){enabled=value&&AdminFeatures.enabled("chams");VisualTargets.invalidate()}
    fun reset(){enabled=false;VisualTargets.invalidate()}
}
object AdminESP {
    var enabled=false;private set
    fun active()=enabled&&AdminFeatures.enabled("esp")
    fun setEnabled(value: Boolean){enabled=value&&AdminFeatures.enabled("esp");VisualTargets.invalidate()}
    fun reset(){enabled=false;VisualTargets.invalidate()}
}
