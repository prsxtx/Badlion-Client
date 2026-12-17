package org.polyfrost.polyplus.client.admin.visual

import org.lwjgl.BufferUtils
import org.lwjgl.opengl.GL11.*
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import javax.imageio.ImageIO

/** File decoding is off the render thread; only texture upload happens inside the owned GL pass. */
object VisualImage {
    data class Image(val texture: Int,val width: Int,val height: Int)
    internal data class Decoded(val width: Int,val height: Int,val rgba: ByteArray)
    private val io=Executors.newSingleThreadExecutor {r->Thread(r,"Badlion-Chams-Image").apply {isDaemon=true}}
    private var requested="";private var pending: CompletableFuture<Decoded>?=null
    private var image: Image?=null
    var error: String?=null;private set
    fun current(file: String): Image? {
        if(file!=requested) {
            requested=file;pending?.cancel(false);pending=null;image?.let {glDeleteTextures(it.texture)};image=null;error=null
            if(file.isNotBlank())pending=CompletableFuture.supplyAsync({
                decode(file)
            },io)
        }
        val future=pending
        if(future!=null&&future.isDone) {
            pending=null
            runCatching {
                val decoded=future.join();val texture=glGenTextures();glBindTexture(GL_TEXTURE_2D,texture)
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST)
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE)
                val bytes=BufferUtils.createByteBuffer(decoded.rgba.size).put(decoded.rgba).flip()
                val keys=intArrayOf(GL_UNPACK_ALIGNMENT,GL_UNPACK_ROW_LENGTH,GL_UNPACK_SKIP_ROWS,GL_UNPACK_SKIP_PIXELS,GL_UNPACK_SWAP_BYTES,GL_UNPACK_LSB_FIRST)
                val old=keys.map(::glGetInteger);val unpack=glGetInteger(org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER_BINDING)
                try {
                    org.lwjgl.opengl.GL15.glBindBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER,0)
                    for(key in keys)glPixelStorei(key,if(key==GL_UNPACK_ALIGNMENT)1 else 0)
                    glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,decoded.width,decoded.height,0,GL_RGBA,GL_UNSIGNED_BYTE,bytes)
                } finally {
                    keys.forEachIndexed {i,key->glPixelStorei(key,old[i])}
                    org.lwjgl.opengl.GL15.glBindBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER,unpack)
                }
                image=Image(texture,decoded.width,decoded.height)
            }.onFailure {error="Image unavailable: ${it.cause?.message?:it.message}"}
        }
        return image
    }
    internal fun decode(file: String): Decoded {
        val path=Path.of(file);require(path.fileName.toString().substringAfterLast('.').lowercase() in listOf("png","jpg","jpeg"))
                require(Files.isRegularFile(path)&&Files.size(path)<=32*1024*1024)
                return ImageIO.createImageInputStream(path.toFile()).use {input->
                    val readers=ImageIO.getImageReaders(input);require(readers.hasNext())
                    val reader=readers.next()
                    try {reader.input=input;val w=reader.getWidth(0);val h=reader.getHeight(0)
                        require(w in 1..8192&&h in 1..8192&&w.toLong()*h<=16*1024*1024)
                        val bitmap=reader.read(0);val pixels=ByteArray(w*h*4)
                        for(y in 0 until h)for(x in 0 until w){val c=bitmap.getRGB(x,y);val i=((h-1-y)*w+x)*4;pixels[i]=(c ushr 16).toByte();pixels[i+1]=(c ushr 8).toByte();pixels[i+2]=c.toByte();pixels[i+3]=(c ushr 24).toByte()}
                        return@use Decoded(w,h,pixels)
                    }finally{reader.dispose()}
                }
    }
    fun close(){pending?.cancel(false);pending=null;image?.let {glDeleteTextures(it.texture)};image=null;requested="";error=null}
}
