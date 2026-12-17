package org.polyfrost.polyplus.client.admin.aiming
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import kotlin.random.Random

class PrivateRotationsTest {
    @Test fun `all rotation modes retain finite angles at wrap and pitch boundaries`() {
        for(mode in PrivateRotationOptions.MODES) {
            val o=PrivateRotationOptions().apply {this.mode=mode}
            val engine=PrivateRotations(Random(6));var current=AimRotation(179f,-88f)
            repeat(20){current=engine.process(o,current,AimRotation(-175f,80f),4.0,false,predict={_,_->floatArrayOf(2f,1f)});assertTrue(current.yaw.isFinite()&&current.pitch in -90f..90f)}
        }
    }
    @Test fun `unavailable or invalid AI prediction uses the original interpolation fallback`() {
        fun run(prediction: ((String,FloatArray)->FloatArray?)?)=PrivateRotations(Random(9)).process(PrivateRotationOptions().apply {mode="AI"},AimRotation(0f,0f),AimRotation(40f,20f),3.0,false,predict=prediction)
        assertEquals(run(null),run {_,_->floatArrayOf(Float.NaN,0f)})
        assertEquals(run(null),run {_,_->throw IllegalStateException("Unavailable model")})
    }
    @Test fun `AI receives wrapped deltas speed and squared box distance and applies multipliers`() {
        val o=PrivateRotationOptions().apply {mode="AI";ai.correction="None"}
        val result=PrivateRotations(Random(1)).process(o,AimRotation(179f,0f),AimRotation(-179f,10f),9.0,false,.4f) {name,input->
            assertEquals("21KC11KP",name);assertArrayEquals(floatArrayOf(2f,10f,0f,0f,.4f,9f),input,0f);floatArrayOf(2f,-1f)
        }
        assertEquals(AimRotation(182f,-1f),result)
    }
    @Test fun `acceleration limits turn change while dynamic error and sigmoid options remain independent`() {
        val o=PrivateRotationOptions().apply {mode="Acceleration";acceleration.accelerationError=false;acceleration.constantError=false;acceleration.coefDistance=0f;acceleration.yawMin=20f;acceleration.yawMax=20f}
        val engine=PrivateRotations(Random(0));val first=engine.process(o,AimRotation(0f,0f),AimRotation(90f,0f),0.0,false)
        assertEquals(20f,first.yaw,0f)
        val second=engine.process(o,first,AimRotation(90f,0f),0.0,false);assertEquals(60f,second.yaw,0f)
        engine.reset();o.acceleration.sigmoid=true;val slow=engine.process(o,AimRotation(0f,0f),AimRotation(90f,0f),0.0,false);assertTrue(slow.yaw in 0f..20f)
    }
    @Test fun `nested ranges and model names are validated before rotation`() {
        val o=PrivateRotationOptions();o.validate()
        o.ai.model="../outside";assertThrows(IllegalArgumentException::class.java){o.validate()}
        o.ai.model="19KC8KP";o.acceleration.yawMax=Float.NaN;assertThrows(IllegalArgumentException::class.java){o.validate()}
        o.acceleration.yawMax=25f;o.shortStop.durationMin=5;assertThrows(IllegalArgumentException::class.java){o.validate()}
    }
}
