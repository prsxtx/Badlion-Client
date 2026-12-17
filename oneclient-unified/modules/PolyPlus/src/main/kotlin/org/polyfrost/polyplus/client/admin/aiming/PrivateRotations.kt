/* RotationsValueGroup, Acceleration/AI/Fail/ShortStop, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin.aiming

import kotlin.math.*
import kotlin.random.Random

class PrivateRotationOptions {
    var mode="Linear"
    var smoothing=AngleSmoothing.Options().apply {mode="Linear"}
    var movementCorrection="Silent"
    var resetThreshold=2f
    var ticksUntilReset=5
    var acceleration=Acceleration()
    var shortStop=ShortStop()
    var fail=Fail()
    var ai=Ai()
    class Acceleration {
        var yawMin=20f;var yawMax=25f;var pitchMin=20f;var pitchMax=25f
        var dynamic=false;var coefDistance=-1.393f
        var crosshairYawMin=17f;var crosshairYawMax=20f;var crosshairPitchMin=17f;var crosshairPitchMax=20f
        var accelerationError=true;var yawAccelError=.1f;var pitchAccelError=.1f
        var constantError=true;var yawConstantError=.1f;var pitchConstantError=.1f
        var sigmoid=false;var steepness=10f;var midpoint=.3f
    }
    class ShortStop {var enabled=false;var rate=3;var durationMin=1;var durationMax=2}
    class Fail {
        var enabled=false;var rate=3;var factor=.04f
        var horizontalMin=5f;var horizontalMax=10f;var verticalMin=0f;var verticalMax=2f
        var transitionMin=1;var transitionMax=4
    }
    class Ai {
        var model="21KC11KP";var yawMultiplier=1.5f;var pitchMultiplier=1f
        var correction="Interpolation"
        var smoothing=AngleSmoothing.Options().apply {
            horizontalPercentMin=2;horizontalPercentMax=5;verticalPercentMin=2;verticalPercentMax=5
            linearHorizontalMin=5f;linearHorizontalMax=5f;linearVerticalMin=5f;linearVerticalMax=5f
        }
    }
    fun validate() {
        require(mode in MODES&&movementCorrection in CORRECTIONS)
        require(resetThreshold.isFinite()&&resetThreshold in 1f..180f&&ticksUntilReset in 1..30)
        smoothing.validate();ai.smoothing.validate()
        fun bound(v: Float,min: Float,max: Float){require(v.isFinite()&&v in min..max)}
        fun range(a: Float,b: Float,min: Float,max: Float){bound(a,min,max);bound(b,a,max)}
        acceleration.run {
            range(yawMin,yawMax,1f,180f);range(pitchMin,pitchMax,1f,180f)
            range(crosshairYawMin,crosshairYawMax,1f,180f);range(crosshairPitchMin,crosshairPitchMax,1f,180f)
            bound(coefDistance,-2f,2f);bound(yawAccelError,.01f,1f);bound(pitchAccelError,.01f,1f)
            bound(yawConstantError,.01f,1f);bound(pitchConstantError,.01f,1f);bound(steepness,0f,20f);bound(midpoint,0f,1f)
        }
        require(shortStop.rate in 1..25&&shortStop.durationMin in 1..5&&shortStop.durationMax in shortStop.durationMin..5)
        fail.run {
            require(rate in 1..100&&transitionMin in 0..20&&transitionMax in transitionMin..20)
            bound(factor,.01f,.99f);range(horizontalMin,horizontalMax,1f,90f);range(verticalMin,verticalMax,0f,90f)
        }
        require(ai.model.matches(Regex("[A-Za-z0-9_. -]{1,80}"))&&ai.model!="."&&ai.model!="..")
        require(ai.correction in listOf("Interpolation","Linear","None"));bound(ai.yawMultiplier,.5f,2f);bound(ai.pitchMultiplier,.5f,2f)
    }
    companion object {
        val MODES=listOf("Linear","Sigmoid","Interpolation","Acceleration","AI")
        val CORRECTIONS=listOf("Off","Strict","Silent","ChangeLook")
    }
}

class PrivateRotations(private val random: Random=Random.Default) {
    private val smoothing=AngleSmoothing(random)
    private var previous: AimRotation?=null
    private var previousTarget: AimRotation?=null
    private var stopTicks=0;private var stopDuration=0
    private var failTicks=0;private var failDuration=0;private var shift=AimRotation(0f,0f)
    fun reset(){previous=null;previousTarget=null;stopTicks=0;stopDuration=0;failTicks=0;failDuration=0;shift=AimRotation(0f,0f)}
    private fun number(a: Float,b: Float)=a+random.nextFloat()*(b-a)
    fun process(o: PrivateRotationOptions,current: AimRotation,target: AimRotation,distance: Double,crosshair: Boolean,
                inputSpeed: Float=0f,predict: ((String,FloatArray)->FloatArray?)?=null): AimRotation {
        o.validate();val before=previous?:current
        val delta=current.deltaTo(target);val velocity=before.deltaTo(current)
        var result=when(o.mode) {
            "Acceleration"->{
                val a=o.acceleration
                val d=if(a.sigmoid)(1/(1+exp((-a.steepness*(sqrt(delta.first*delta.first+delta.second*delta.second)/120-a.midpoint)).toDouble()))).toFloat() else 1f
                val dynamic=a.dynamic&&crosshair
                val offset=(a.coefDistance*distance).toFloat()
                fun axis(diff: Float,prev: Float,min: Float,max: Float,ae: Float,ce: Float): Float {
                    val change=AimRotation.wrap(diff-prev).coerceIn(-number(min,max)+offset,number(min,max)+offset)*d
                    return prev+change+(if(a.accelerationError)change*number(-ae,ae) else 0f)+(if(a.constantError)number(-ce,ce) else 0f)
                }
                AimRotation(current.yaw+axis(delta.first,velocity.first,if(dynamic)a.crosshairYawMin else a.yawMin,if(dynamic)a.crosshairYawMax else a.yawMax,a.yawAccelError,a.yawConstantError),
                    current.pitch+axis(delta.second,velocity.second,if(dynamic)a.crosshairPitchMin else a.pitchMin,if(dynamic)a.crosshairPitchMax else a.pitchMax,a.pitchAccelError,a.pitchConstantError))
            }
            "AI"->{
                val output=runCatching {predict?.invoke(o.ai.model,floatArrayOf(delta.first,delta.second,velocity.first,velocity.second,inputSpeed,distance.toFloat()))}.getOrNull()
                if(output==null||output.size<2||output.any {!it.isFinite()}) {
                    o.smoothing.mode="Interpolation";smoothing.process(o.smoothing,current,target,previousTarget)
                } else {
                    val model=AimRotation(current.yaw+output[0]*o.ai.yawMultiplier,current.pitch+output[1]*o.ai.pitchMultiplier)
                    if(o.ai.correction=="None")model else {o.ai.smoothing.mode=o.ai.correction;smoothing.process(o.ai.smoothing,model,target,previousTarget)}
                }
            }
            else->{o.smoothing.mode=o.mode;smoothing.process(o.smoothing,current,target,previousTarget)}
        }
        if(o.fail.enabled) {
            val f=o.fail
            if(number(0f,100f)<f.rate) {
                failDuration=random.nextInt(f.transitionMin,f.transitionMax+1);failTicks=0
                shift=AimRotation(number(f.horizontalMin,f.horizontalMax)*(if(random.nextBoolean())1 else -1),number(f.verticalMin,f.verticalMax)*(if(random.nextBoolean())1 else -1))
            } else failTicks++
            if(failTicks<failDuration&&previous!=null)result=AimRotation(result.yaw+(before.yaw-current.yaw)*f.factor+shift.yaw,result.pitch+(before.pitch-current.pitch)*f.factor+shift.pitch)
        }
        if(o.shortStop.enabled) {
            val s=o.shortStop
            if(stopDuration==0||random.nextInt(100)<s.rate){stopDuration=random.nextInt(s.durationMin,s.durationMax+1);stopTicks=0}
            if(stopTicks<stopDuration){stopTicks++;result=current.towards(result,number(0f,.1f),number(0f,.1f))}
        }
        previous=current;previousTarget=target
        return AimRotation(result.yaw,result.pitch.coerceIn(-90f,90f))
    }
}
