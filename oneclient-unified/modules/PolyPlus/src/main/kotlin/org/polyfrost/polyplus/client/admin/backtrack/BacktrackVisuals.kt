/* BlinkEspBox / BlinkEspWireframe native view, LiquidBounce 0.43.0, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin.backtrack

import org.polyfrost.polyplus.client.admin.AdminBacktrack
import org.polyfrost.polyplus.client.admin.BacktrackOptions
import org.polyfrost.polyplus.client.admin.aiming.*
//? if > 1.8.9
import net.minecraft.world.entity.LivingEntity

internal object BacktrackVisuals {
    fun quads(camera: AimVector,partial: Float): List<MarkerQuad> {
        val entity=AdminBacktrack.trackedEntity()?:return emptyList()
        val position=AdminBacktrack.trackedPosition()?:return emptyList()
        val options=BacktrackOptions.snapshot()
        //? if > 1.8.9 {
        val yaw=entity.yRot;val pitch=entity.xRot
        val pose=when(entity.pose.name) {"CROUCHING"->"Crouching";"SWIMMING"->"Swimming";else->"Standing"}
        val swim=(entity as? LivingEntity)?.getSwimAmount(partial)?:0f
        val width=entity.bbWidth.toDouble();val height=entity.bbHeight.toDouble()
        //?} else {
        /*val yaw=entity.yaw;val pitch=entity.pitch
        val pose=if(entity.isSneaking)"Crouching" else "Standing";val swim=0f
        val width=entity.width.toDouble();val height=entity.height.toDouble()
        *///?}
        return when(options.esp) {
            "Box"->BacktrackWireframe.box(AimBox(-width/2-.05,-.05,-width/2-.05,width/2+.05,height+.05,width/2+.05),position,camera,
                TargetRenderingOptions.argb(options.boxColor),TargetRenderingOptions.argb(options.boxOutline))
            "Wireframe"->BacktrackWireframe.world(BacktrackWireframe.Pose(position,yaw,pitch,pose,swim),camera,
                TargetRenderingOptions.argb(options.wireColor),TargetRenderingOptions.argb(options.wireOutline))
            else->emptyList()
        }
    }
}
