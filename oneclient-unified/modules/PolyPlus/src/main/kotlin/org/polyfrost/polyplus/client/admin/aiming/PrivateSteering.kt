/* RotationManager movement correction, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin.aiming
import kotlin.math.*

object PrivateSteering {
    /** Original eight-direction inverse search, retaining sneak/use-item scaling. */
    @JvmStatic fun silent(strafe: Double,forward: Double,viewYaw: Float,managedYaw: Float): Pair<Double,Double> {
        val delta=Math.toRadians((viewYaw-managedYaw).toDouble());val c=cos(delta);val s=sin(delta)
        val wantedX=strafe.sign.toInt();val wantedZ=forward.sign.toInt()
        val scale=max(abs(strafe),abs(forward))
        for(z in -1..1)for(x in -1..1)if((x*c-z*s).roundToInt()==wantedX&&(z*c+x*s).roundToInt()==wantedZ)return x*scale to z*scale
        return strafe to forward
    }
}
