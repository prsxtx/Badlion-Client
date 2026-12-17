@file:OptIn(org.polyfrost.oneconfig.api.ui.v1.ExperimentalOneConfigUiApi::class)
package org.polyfrost.polyplus.client.gui
import androidx.compose.runtime.Composable
import org.polyfrost.polyplus.client.admin.aiming.PrivateRotationOptions

@Composable internal fun PrivateRotationsForm(form: AdminOptionForm,o: PrivateRotationOptions,prefix: String="rotations",combat: Boolean=true) {
    fun path(s: String)="$prefix.$s"
    form.choice("Angle smooth",path("mode"),if(combat)PrivateRotationOptions.MODES else listOf("Linear","Sigmoid","Acceleration"))
    form.choice("Movement correction",path("movementCorrection"),PrivateRotationOptions.CORRECTIONS)
    form.number("Reset threshold",path("resetThreshold"),1.0,180.0);form.number("Ticks until reset",path("ticksUntilReset"),1.0,30.0)
    @Composable fun smoothing(mode: String,p: String) {
        if(mode=="Linear"||mode=="Sigmoid") {
            val stem=mode.lowercase()
            for(axis in listOf("Horizontal","Vertical"))for(end in listOf("Min","Max"))form.number("$axis speed $end","$p.$stem$axis$end",0.0,180.0)
            if(mode=="Sigmoid"){form.number("Steepness","$p.sigmoidSteepness",0.0,20.0);form.number("Midpoint","$p.sigmoidMidpoint",0.0,1.0)}
        } else if(mode=="Interpolation") {
            for(axis in listOf("horizontal","vertical"))for(end in listOf("Min","Max"))form.number("$axis percent $end","$p.${axis}Percent$end",1.0,100.0)
            form.number("Direction change min","$p.directionChangeMin",0.0,100.0);form.number("Direction change max","$p.directionChangeMax",0.0,100.0)
            form.number("Interpolation midpoint","$p.interpolationMidpoint",0.0,1.0)
        }
    }
    when(o.mode) {
        "Linear","Sigmoid","Interpolation"->smoothing(o.mode,path("smoothing"))
        "Acceleration"->{
            val a=path("acceleration")
            for(axis in listOf("yaw","pitch"))for(end in listOf("Min","Max"))form.number("$axis acceleration $end","$a.$axis$end",1.0,180.0)
            form.toggle("Dynamic acceleration","$a.dynamic")
            if(o.acceleration.dynamic) {
                form.number("Distance coefficient","$a.coefDistance",-2.0,2.0)
                for(axis in listOf("Yaw","Pitch"))for(end in listOf("Min","Max"))form.number("Crosshair $axis $end","$a.crosshair$axis$end",1.0,180.0)
            }
            form.toggle("Acceleration error","$a.accelerationError")
            if(o.acceleration.accelerationError){form.number("Yaw acceleration error","$a.yawAccelError",.01,1.0);form.number("Pitch acceleration error","$a.pitchAccelError",.01,1.0)}
            form.toggle("Constant error","$a.constantError")
            if(o.acceleration.constantError){form.number("Yaw constant error","$a.yawConstantError",.01,1.0);form.number("Pitch constant error","$a.pitchConstantError",.01,1.0)}
            form.toggle("Sigmoid deceleration","$a.sigmoid")
            if(o.acceleration.sigmoid){form.number("Deceleration steepness","$a.steepness",0.0,20.0);form.number("Deceleration midpoint","$a.midpoint",0.0,1.0)}
        }
        "AI"->{
            form.text("Model",path("ai.model"),80)
            form.number("Yaw output multiplier",path("ai.yawMultiplier"),.5,2.0);form.number("Pitch output multiplier",path("ai.pitchMultiplier"),.5,2.0)
            form.choice("AI correction",path("ai.correction"),listOf("Interpolation","Linear","None"))
            smoothing(o.ai.correction,path("ai.smoothing"))
        }
    }
    if(combat) {
        form.toggle("Short stop",path("shortStop.enabled"))
        if(o.shortStop.enabled) {
            form.number("Stop rate (%)",path("shortStop.rate"),1.0,25.0)
            form.number("Stop duration min",path("shortStop.durationMin"),1.0,5.0);form.number("Stop duration max",path("shortStop.durationMax"),1.0,5.0)
        }
        form.toggle("Fail",path("fail.enabled"))
        if(o.fail.enabled) {
            form.number("Fail rate (%)",path("fail.rate"),1.0,100.0);form.number("Fail factor",path("fail.factor"),.01,.99)
            for(axis in listOf("horizontal","vertical"))for(end in listOf("Min","Max"))form.number("Fail $axis $end",path("fail.$axis$end"),if(axis=="vertical")0.0 else 1.0,90.0)
            form.number("Transition duration min",path("fail.transitionMin"),0.0,20.0);form.number("Transition duration max",path("fail.transitionMax"),0.0,20.0)
        }
    }
}
