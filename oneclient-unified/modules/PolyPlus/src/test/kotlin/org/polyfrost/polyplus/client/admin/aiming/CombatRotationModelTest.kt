package org.polyfrost.polyplus.client.admin.aiming
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path

class CombatRotationModelTest {
    private fun bytes(name: String)=Files.readAllBytes(Path.of("oneclient-unified/modules/PolyPlus/src/main/resources/assets/polyplus/admin-models/$name.params"))
    @Test fun `both original models match independent forty digit decimal inference`() {
        val cases=listOf(floatArrayOf(0f,0f,0f,0f,0f,0f),floatArrayOf(60f,-12f,2f,1f,.4f,9f),floatArrayOf(-179f,30f,-5f,2f,.8f,36f))
        val expected=mapOf("21kc11kp" to listOf(floatArrayOf(.070396794f,.002833353f),floatArrayOf(9.191336f,1.1750305f),floatArrayOf(-7.043457f,1.9364825f)),
            "19kc8kp" to listOf(floatArrayOf(.18326999f,.1163609f),floatArrayOf(3.5669835f,1.0312387f),floatArrayOf(-57.180447f,.18743801f)))
        for((name,outputs)in expected){val model=CombatRotationModel.read(bytes(name));for(i in cases.indices)assertArrayEquals(outputs[i],model.predict(cases[i]),.0002f,"$name sample $i")}
    }
    @Test fun `model reader rejects corruption truncated tensors and trailing parameters`() {
        val good=bytes("21kc11kp")
        assertThrows(IllegalArgumentException::class.java){CombatRotationModel.read(good.copyOfRange(0,100))}
        assertThrows(IllegalArgumentException::class.java){CombatRotationModel.read(good+byteArrayOf(0))}
        val bad=good.copyOf();bad[0]=0;assertThrows(IllegalArgumentException::class.java){CombatRotationModel.read(bad)}
    }
    @Test fun `inference refuses nonfinite or wrongly sized input`() {
        val model=CombatRotationModel.read(bytes("19kc8kp"))
        assertThrows(IllegalArgumentException::class.java){model.predict(FloatArray(5))}
        assertThrows(IllegalArgumentException::class.java){model.predict(floatArrayOf(Float.NaN,0f,0f,0f,0f,0f))}
    }
    @Test fun `each model prediction has independent storage and deterministic weights`() {
        val model=CombatRotationModel.read(bytes("21kc11kp"));val input=FloatArray(6)
        val result=model.predict(input);val original=result.copyOf();result[0]=999f
        assertArrayEquals(original,model.predict(input),0f);assertArrayEquals(FloatArray(6),input,0f)
    }
    @Test fun `model evaluation remains finite across ordinary combat inputs`() {
        for(name in listOf("21kc11kp","19kc8kp")) {
            val model=CombatRotationModel.read(bytes(name))
            for(yaw in -180..180 step 15)for(pitch in -90..90 step 30)assertTrue(model.predict(floatArrayOf(yaw.toFloat(),pitch.toFloat(),5f,-2f,.8f,100f)).all(Float::isFinite))
        }
    }
}
