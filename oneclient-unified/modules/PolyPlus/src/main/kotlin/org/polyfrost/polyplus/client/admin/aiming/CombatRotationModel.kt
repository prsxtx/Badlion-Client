/* ModelWrapper MLP and CombatSample adaptation, CCBlueX, GPL-3.0-or-later.
 * CPU inference reads the original DJL FLOAT32 parameters without loading a native engine.
 */
package org.polyfrost.polyplus.client.admin.aiming

import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

class CombatRotationModel private constructor(private val tensors: List<FloatArray>) {
    fun predict(input: FloatArray): FloatArray {
        require(input.size==6&&input.all(Float::isFinite))
        var values=input
        var at=0
        for(size in intArrayOf(128,64,32,2)) {
            val weights=tensors[at++];val bias=tensors[at++]
            val next=FloatArray(size) {row->
                var sum=0f
                for(i in values.indices)sum+=values[i]*weights[row*values.size+i]
                sum+bias[row]
            }
            if(size!=2) {
                val gamma=tensors[at++];val beta=tensors[at++];val mean=tensors[at++];val variance=tensors[at++]
                for(i in next.indices)next[i]=((next[i]-mean[i])/sqrt(variance[i]+1e-5f)*gamma[i]+beta[i]).coerceAtLeast(0f)
            }
            values=next
        }
        require(values.all(Float::isFinite));return values
    }
    companion object {
        /** Only the fixed upstream 6→128→64→32→2 network is accepted. */
        fun read(bytes: ByteArray): CombatRotationModel {
            require(bytes.size in 100..2_000_000&&bytes.copyOfRange(0,4).contentEquals("DJL@".toByteArray()))
            val tensors=ArrayList<FloatArray>();var cursor=4;var inputs=6
            for(size in intArrayOf(128,64,32,2)) {
                val names=if(size==2)listOf("weight","bias") else listOf("weight","bias","gamma","beta","runningMean","runningVar")
                for(name in names) {
                    var marker=-1
                    for(i in cursor until bytes.size-6)if(bytes[i]==0.toByte()&&bytes[i+1]==4.toByte()&&bytes[i+2]==78.toByte()&&bytes[i+3]==68.toByte()&&bytes[i+4]==65.toByte()&&bytes[i+5]==82.toByte()){marker=i;break}
                    require(marker>=0){"Missing model parameter $name"}
                    val raw=ByteArrayInputStream(bytes,marker,bytes.size-marker);val stream=DataInputStream(raw)
                    require(stream.readUTF()=="NDAR"&&stream.readInt()==3&&stream.readBoolean())
                    require(stream.readUTF()==name&&stream.readUTF()=="DENSE"&&stream.readUTF()=="FLOAT32")
                    val dimensions=stream.readInt();require(dimensions==if(name=="weight")2 else 1)
                    val shape=LongArray(dimensions){stream.readLong()}
                    require(shape.contentEquals(if(dimensions==2)longArrayOf(size.toLong(),inputs.toLong()) else longArrayOf(size.toLong())))
                    val layout=stream.readInt();require(layout==dimensions);repeat(layout){stream.readChar()}
                    val order=if(stream.readByte()==62.toByte())ByteOrder.BIG_ENDIAN else ByteOrder.LITTLE_ENDIAN
                    val length=stream.readInt();val count=if(dimensions==2)size*inputs else size;require(length==count*4)
                    val buffer=ByteBuffer.wrap(stream.readNBytes(length)).order(order);require(buffer.remaining()==length)
                    val data=FloatArray(count){buffer.float};require(data.all(Float::isFinite));tensors+=data
                    cursor=bytes.size-raw.available()
                }
                inputs=size
            }
            require(tensors.size==20&&cursor==bytes.size){"Unexpected model architecture or trailing parameters"}
            return CombatRotationModel(tensors)
        }
    }
}
