package org.polyfrost.polyplus.client.admin.aiming

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import net.minecraft.resources.Identifier
import org.polyfrost.polyplus.client.PolyPlusClient
import org.polyfrost.polyplus.client.cosmetics.assets.RemoteTextures
import org.polyfrost.polyplus.client.utils.ClientPlatform
import java.nio.file.Files
import java.nio.file.Paths
import java.util.concurrent.atomic.AtomicLong

/** Decode each chosen file once off-thread; late uploads cannot replace a newer selection. */
internal object AdminTargetTextures {
    private val generation=AtomicLong()
    private var requested=""
    @Volatile private var loaded: Identifier?=null
    @Volatile var error: String?=null; private set
    fun reset() {
        requested="";generation.incrementAndGet();loaded?.let(RemoteTextures::release);loaded=null;error=null
    }
    fun tick(options: TargetRenderingOptions) {
        val file=if(options.enabled&&options.mode=="Image"&&options.image.source=="Custom")options.image.file else ""
        if(file==requested)return
        reset();requested=file
        if(file.isBlank())return
        val version=generation.get();val id=Identifier.fromNamespaceAndPath("polyplus","admin/target_custom_$version")
        PolyPlusClient.SCOPE.launch(Dispatchers.IO) {
            val result=runCatching {
                val path=Paths.get(file)
                require(Files.isRegularFile(path)&&Files.size(path)<=16*1024*1024) { "Choose a PNG or JPG image up to 16 MB" }
                // Header-only inspection bounds the native texture allocation before decoding.
                javax.imageio.ImageIO.createImageInputStream(path.toFile()).use { input ->
                    require(input!=null);val readers=javax.imageio.ImageIO.getImageReaders(input);require(readers.hasNext()) { "Choose a PNG or JPG image" }
                    val reader=readers.next()
                    try { reader.input=input;val w=reader.getWidth(0);val h=reader.getHeight(0)
                        require(w in 1..8192&&h in 1..8192&&w.toLong()*h<=16_777_216) { "Image dimensions are too large" }
                    } finally { reader.dispose() }
                }
                if(generation.get()!=version)return@runCatching null
                RemoteTextures.register(id,path)
            }
            ClientPlatform.runOnMain {
                if(generation.get()!=version) { RemoteTextures.release(id);return@runOnMain }
                loaded=result.getOrNull();error=result.exceptionOrNull()?.message
            }
        }
    }
    fun image(options: TargetRenderingOptions.Image): String? = if(options.source=="Builtin")
        "polyplus:textures/admin/${if(options.preset=="Marker2")"target2" else "target"}.png" else loaded?.toString()
}
