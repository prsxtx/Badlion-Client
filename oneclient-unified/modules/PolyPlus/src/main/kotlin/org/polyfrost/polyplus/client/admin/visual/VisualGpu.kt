/* Portable native GPU passes for Chams/ESP (OpenGL and Vulkan resources stay separate).
 * Effect shaders retain LiquidBounce 0.43.0 attribution, GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin.visual

//? if >= 1.21.11 {
import com.mojang.blaze3d.pipeline.RenderTarget
import com.mojang.blaze3d.pipeline.TextureTarget
import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.PostChain
import net.minecraft.client.renderer.PostPass
import net.minecraft.resources.Identifier
import org.polyfrost.oneconfig.internal.mixin.render.PostChainAccessor
import org.polyfrost.oneconfig.internal.mixin.render.PostPassAccessor
import org.polyfrost.polyplus.client.admin.*
import org.polyfrost.polyplus.client.admin.aiming.TargetRenderingOptions
import org.lwjgl.system.MemoryStack
//? if >= 26.3 {
import com.mojang.renderpearl.api.buffers.GpuBuffer
import com.mojang.renderpearl.api.textures.GpuTextureView
import com.mojang.renderpearl.api.textures.FilterMode
import com.mojang.renderpearl.api.GpuFormat
//?} else {
/*import com.mojang.blaze3d.buffers.GpuBuffer
import com.mojang.blaze3d.textures.GpuTextureView
import com.mojang.blaze3d.textures.FilterMode
//? if >= 26.2 {
import com.mojang.blaze3d.GpuFormat
//?}
*///?}
import org.joml.Vector4f
import org.joml.Vector4fc
import java.util.Optional
//? if < 26.2
//import java.util.OptionalInt

object VisualGpu {
    private val CHAIN=Identifier.fromNamespaceAndPath("polyplus","admin_visuals")
    private val OUT=Identifier.fromNamespaceAndPath("polyplus","admin_visuals_out")
    private val names=listOf("overlay","mask","field_rows","field_columns","vanilla","smooth","outline","neon","rainbow","ripple","hologram","halftone","chromatic","aura","chams_image")
    private val targets=HashMap<String,RenderTarget>()
    private val buffers=ArrayList<GpuBuffer>()
    private var w=0;private var h=0
    var drawnModels=0;private set
    var effectPasses=0;private set
    private fun target(name: String): RenderTarget=targets.getOrPut(name) {
        //? if >= 26.3 {
        TextureTarget("badlion_admin_$name",w,h,GpuFormat.RGBA8_UNORM,GpuFormat.D32_FLOAT)
        //?} elif >= 26.2 {
        /*TextureTarget("badlion_admin_$name",w,h,true,GpuFormat.RGBA8_UNORM)
        *///?} else {
        /*TextureTarget("badlion_admin_$name",w,h,true)
        *///?}
    }
    private fun uniform(vararg values: Float): GpuBuffer=MemoryStack.stackPush().use {stack->
        val bytes=stack.calloc(((values.size*4+15)/16)*16)
        for(value in values)bytes.putFloat(value)
        bytes.position(0)
        RenderSystem.getDevice().createBuffer({"Badlion visual uniforms"},GpuBuffer.USAGE_UNIFORM,bytes).also {buffers+=it}
    }
    private fun clear(t: RenderTarget) {
        val encoder=RenderSystem.getDevice().createCommandEncoder()
        //? if >= 26.2 {
        encoder.clearColorTexture(t.colorTexture!!,Vector4f())
        t.depthTexture?.let {encoder.clearDepthTexture(it,0.0)}
        //?} else {
        /*encoder.clearColorTexture(t.colorTexture!!,0)
        t.depthTexture?.let {encoder.clearDepthTexture(it,1.0)}
        *///?}
    }
    private fun draw(pass: PostPass,output: RenderTarget,textures: Map<String,GpuTextureView>,uniforms: Map<String,GpuBuffer> = emptyMap(),linear: Set<String> = emptySet()) {
        val access=pass as PostPassAccessor
        //? if >= 26.2 {
        val empty=Optional.empty<Vector4fc>()
        //?} else
        //val empty=OptionalInt.empty()
        RenderSystem.getDevice().createCommandEncoder().createRenderPass({"Badlion admin visual"},output.colorTextureView!!,empty).use {rp->
            //? if >= 26.3 {
            rp.setPipeline(RenderSystem.getCompiledPipeline(access.`oneconfig$getPipeline`()))
            //?} else
            //rp.setPipeline(access.`oneconfig$getPipeline`())
            RenderSystem.bindDefaultUniforms(rp)
            for((name,buffer)in access.`oneconfig$getCustomUniforms`())rp.setUniform(name,buffer)
            for((name,buffer)in uniforms)rp.setUniform(name,buffer)
            for((name,view)in textures) {
                val sampler=RenderSystem.getSamplerCache().getClampToEdge(if(name in linear)FilterMode.LINEAR else FilterMode.NEAREST)
                //? if >= 26.3 {
                rp.setUniform(name,view,sampler)
                //?} else
                //rp.bindTexture(name,view,sampler)
            }
            //? if >= 26.2 {
            rp.draw(3,1,0,0)
            //?} else
            //rp.draw(0,3)
        }
        effectPasses++
    }
    fun render(frame: NativeVisualRenderer.Frame,main: RenderTarget) {
        drawnModels=0;effectPasses=0
        buffers.forEach {it.close()};buffers.clear()
        if(w!=main.width||h!=main.height){targets.values.forEach {it.destroyBuffers()};targets.clear();w=main.width;h=main.height}
        val chain=Minecraft.getInstance().shaderManager.getPostChain(CHAIN,setOf(PostChain.MAIN_TARGET_ID,OUT))?:error("Admin visual post chain unavailable")
        val native=(chain as PostChainAccessor).`oneconfig$getPasses`();check(native.size==names.size)
        val passes=names.zip(native).toMap()
        val info=uniform(*FloatArray(64){if(it%2==0)w.toFloat() else h.toFloat()})
        val work=target("work");var mask=target("mask_a");var nextMask=target("mask_b");clear(mask)
        val chams=ChamsOptions.snapshot();val esp=EspOptions.snapshot()
        fun composite(input: GpuTextureView) {
            draw(passes.getValue("overlay"),work,mapOf("InSampler" to input,"SceneSampler" to main.colorTextureView!!),mapOf("SamplerInfo" to info))
            RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(work.colorTexture!!,main.colorTexture!!,0,0,0,0,0,w,h)
        }
        val chamsActive=AdminChams.active();val espActive=AdminESP.active()&&esp.mode=="Glow"
        var start=0
        while(start<frame.models.size) {
            val entry=frame.models[start]
            val drawChams=entry.chams&&chamsActive;val color=entry.espColor.takeIf {espActive}
            if(!drawChams&&color==null){start++;continue}
            var end=start+1
            while(end<frame.models.size&&(frame.models[end].chams&&chamsActive)==drawChams&&
                frame.models[end].espColor.takeIf {espActive}==color)end++
            val t=VisualModels.target(w,h);clear(t)
            for(i in start until end)VisualModels.render(frame.models[i].model,frame.camera,frame.rotation,t)
            drawnModels+=end-start
            if(drawChams) {
                val image=if(chams.mode=="Image")VisualGpuImage.current(chams.imageFile) else null
                if(image==null)composite(t.colorTextureView!!)
                else {
                    val m=chams.imageMapping(w,h,image.width,image.height)
                    //? if >= 26.2
                    val reversed=1f
                    //? if < 26.2
                    //val reversed=0f
                    val data=uniform(m[0],m[1],m[2],m[3],if(chams.mapping=="Repeat")1f else 0f,reversed,0f,0f)
                    draw(passes.getValue("chams_image"),work,mapOf("InSampler" to t.colorTextureView!!,"EntityDepthSampler" to t.depthTextureView!!,"SceneDepthSampler" to main.depthTextureView!!,"ImageSampler" to image.texture.textureView,"SceneSampler" to main.colorTextureView!!),mapOf("SamplerInfo" to info,"ChamsData" to data),if(chams.filtering=="Linear")setOf("ImageSampler") else emptySet())
                    RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(work.colorTexture!!,main.colorTexture!!,0,0,0,0,0,w,h)
                }
            }
            if(color!=null) {
                val tint=uniform((color ushr 16 and 255)/255f,(color ushr 8 and 255)/255f,(color and 255)/255f,(color ushr 24)/255f)
                draw(passes.getValue("mask"),nextMask,mapOf("InSampler" to t.colorTextureView!!,"SceneSampler" to mask.colorTextureView!!),mapOf("SamplerInfo" to info,"TintData" to tint))
                val old=mask;mask=nextMask;nextMask=old
            }
            start=end
        }
        if(AdminESP.active()&&esp.mode=="Glow"&&frame.models.any {it.espColor!=null}) {
            val o=esp.glow;val v=o.values();val p=v.params(o.style);val c=TargetRenderingOptions.argb(v.accent)
            val data=uniform(*p,(c ushr 16 and 255)/255f,(c ushr 8 and 255)/255f,(c and 255)/255f,(c ushr 24)/255f,v.range(o.style),v.opacity,0f,0f)
            val axes=ArrayList<Float>();for(a in listOf(org.joml.Vector3f(1f,0f,0f),org.joml.Vector3f(0f,1f,0f),org.joml.Vector3f(0f,0f,-1f))){frame.rotation.transform(a);axes+=a.x;axes+=a.y;axes+=a.z;axes+=0f}
            val lens=org.joml.Matrix4f(frame.projection).mul(org.joml.Matrix4f().rotation(frame.rotation));axes+=1f/lens.m00().coerceAtLeast(.001f);axes+=1f/lens.m11().coerceAtLeast(.001f);axes+=0f;axes+=0f
            val world=uniform((System.currentTimeMillis()%1200000)/1200000f,0f,0f,0f,kotlin.math.floor(frame.camera.x).toFloat(),kotlin.math.floor(frame.camera.y).toFloat(),kotlin.math.floor(frame.camera.z).toFloat(),0f,-(frame.camera.x%1).toFloat(),-(frame.camera.y%1).toFloat(),-(frame.camera.z%1).toFloat(),0f)
            val uniforms=mapOf("VisualWorld" to world,"SamplerInfo" to info,"EffectData" to data,"EffectView" to uniform(*axes.toFloatArray()))
            val rows=target("rows");val field=target("field");val effect=target("effect")
            draw(passes.getValue("field_rows"),rows,mapOf("InSampler" to mask.colorTextureView!!),uniforms)
            draw(passes.getValue("field_columns"),field,mapOf("InSampler" to rows.colorTextureView!!),uniforms)
            clear(effect)
            draw(passes.getValue(o.style.lowercase()),effect,mapOf("InSampler" to field.colorTextureView!!),uniforms)
            composite(effect.colorTextureView!!)
        }
    }
    fun close(){buffers.forEach {it.close()};buffers.clear();targets.values.forEach {it.destroyBuffers()};targets.clear();w=0;h=0;drawnModels=0;effectPasses=0;VisualGpuImage.close()}
}
//?}
