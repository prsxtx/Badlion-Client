package org.polyfrost.polyplus.client.admin.visual
//? if >= 1.21.11 {
import com.mojang.blaze3d.platform.NativeImage
import net.minecraft.client.renderer.texture.DynamicTexture
import org.lwjgl.system.MemoryUtil
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
object VisualGpuImage {
    data class Image(val texture: DynamicTexture,val width: Int,val height: Int,val uploadedPixelCount: Int)
    private val io=Executors.newSingleThreadExecutor {r->Thread(r,"Badlion-Chams-Gpu-Image").apply {isDaemon=true}}
    private var requested="";private var pending: CompletableFuture<VisualImage.Decoded>?=null
    private var image: Image?=null
    var error: String?=null;private set
    fun current(file: String): Image? {
        if(file!=requested){close();requested=file;if(file.isNotBlank())pending=CompletableFuture.supplyAsync({VisualImage.decode(file)},io)}
        val future=pending
        if(future!=null&&future.isDone){pending=null;runCatching {
            val d=future.join();val native=NativeImage(d.width,d.height,true)
            MemoryUtil.memByteBuffer(native.pointer,d.rgba.size).put(d.rgba)
            image=Image(DynamicTexture({"Badlion Chams Image"},native),d.width,d.height,d.width*d.height)
        }.onFailure {error="Image unavailable: ${it.cause?.message?:it.message}"}}
        return image
    }
    fun close(){pending?.cancel(false);pending=null;image?.texture?.close();image=null;requested="";error=null}
}
//?}
