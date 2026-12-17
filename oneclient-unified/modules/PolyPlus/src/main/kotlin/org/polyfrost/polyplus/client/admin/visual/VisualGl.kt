/* Dedicated GPU-only visual passes. Original effect shaders: LiquidBounce 0.43.0,
 * CCBlueX, GPL-3.0-or-later. No screen readback, networking or mutation of vanilla queues. */
package org.polyfrost.polyplus.client.admin.visual

import org.joml.Quaternionf
import org.joml.Vector3f
import org.lwjgl.BufferUtils
import org.lwjgl.opengl.GL11.*
import org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE
import org.lwjgl.opengl.GL13.*
import org.lwjgl.opengl.GL14.*
import org.lwjgl.opengl.GL20.*
import org.lwjgl.opengl.GL30.*
import org.polyfrost.polyplus.client.admin.aiming.*
import java.nio.ByteBuffer

/** All touched OpenGL state is restored, including independent read/draw FBOs and texture units. */
class VisualGlState(hostScope: Boolean = true) {
    // Use the host's cache-aware restore as well as raw state. Native texture uploads
    // must not observe GlStateManager's cache pointing at one of our private textures.
    private val host=if(hostScope)org.polyfrost.oneconfig.internal.ui.compose.opengl.StoredGLState(330).also {it.capture()} else null
    private val program=glGetInteger(GL_CURRENT_PROGRAM);private val vao=glGetInteger(GL_VERTEX_ARRAY_BINDING)
    private val draw=glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);private val read=glGetInteger(GL_READ_FRAMEBUFFER_BINDING)
    private val viewport=BufferUtils.createIntBuffer(16).also {glGetIntegerv(GL_VIEWPORT,it)}
    private val blend=glIsEnabled(GL_BLEND);private val depth=glIsEnabled(GL_DEPTH_TEST);private val cull=glIsEnabled(GL_CULL_FACE);private val scissor=glIsEnabled(GL_SCISSOR_TEST)
    private val depthMask=glGetBoolean(GL_DEPTH_WRITEMASK)
    private val colorMask=BufferUtils.createByteBuffer(4).also {glGetBooleanv(GL_COLOR_WRITEMASK,it)}
    private val equationRgb=glGetInteger(GL_BLEND_EQUATION_RGB);private val equationAlpha=glGetInteger(GL_BLEND_EQUATION_ALPHA)
    private val src=glGetInteger(GL_BLEND_SRC_RGB);private val dst=glGetInteger(GL_BLEND_DST_RGB);private val srcA=glGetInteger(GL_BLEND_SRC_ALPHA);private val dstA=glGetInteger(GL_BLEND_DST_ALPHA)
    private val active=glGetInteger(GL_ACTIVE_TEXTURE)
    private val samplers=IntArray(4)
    private val textures=IntArray(4){i->glActiveTexture(GL_TEXTURE0+i);samplers[i]=glGetInteger(org.lwjgl.opengl.GL33.GL_SAMPLER_BINDING);glGetInteger(GL_TEXTURE_BINDING_2D)}.also {glActiveTexture(active)}
    private val clear=BufferUtils.createFloatBuffer(4).also {glGetFloatv(GL_COLOR_CLEAR_VALUE,it)}
    private val clearDepth=glGetDouble(GL_DEPTH_CLEAR_VALUE)
    //? if = 1.8.9
    //private val legacy=if(!hostScope)org.polyfrost.polyplus.client.admin.backtrack.LegacyModelState() else null
    fun restore() {
        fun flag(key: Int,on: Boolean){if(on)glEnable(key) else glDisable(key)}
        flag(GL_BLEND,blend);flag(GL_DEPTH_TEST,depth);flag(GL_CULL_FACE,cull);flag(GL_SCISSOR_TEST,scissor)
        glBlendFuncSeparate(src,dst,srcA,dstA);glBlendEquationSeparate(equationRgb,equationAlpha)
        glDepthMask(depthMask);glColorMask(colorMask[0].toInt()!=0,colorMask[1].toInt()!=0,colorMask[2].toInt()!=0,colorMask[3].toInt()!=0)
        glClearColor(clear[0],clear[1],clear[2],clear[3]);glClearDepth(clearDepth)
        glUseProgram(program);glBindVertexArray(vao)
        for(i in textures.indices){glActiveTexture(GL_TEXTURE0+i);glBindTexture(GL_TEXTURE_2D,textures[i]);org.lwjgl.opengl.GL33.glBindSampler(i,samplers[i])};glActiveTexture(active)
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER,draw);glBindFramebuffer(GL_READ_FRAMEBUFFER,read);glViewport(viewport[0],viewport[1],viewport[2],viewport[3])
        host?.restore()
        //? if = 1.8.9
        //legacy?.restore()
    }
}
object VisualGl {
    data class Target(val fbo: Int,val texture: Int,val width: Int,val height: Int)
    private val programs=HashMap<String,Int>()
    private val locations=HashMap<Int,MutableMap<String,Int>>()
    private fun location(id: Int,name: String)=locations.getOrPut(id){HashMap()}.getOrPut(name){glGetUniformLocation(id,name)}
    private var vao=0
    private var mask: Target?=null;private var rows: Target?=null;private var field: Target?=null
    private var sceneDepth=0;private var entityDepth=0
    private var width=0;private var height=0
    private var region: IntArray?=null
    private var glowRegion: IntArray?=null
    var drawnModels=0;private set
    var effectPasses=0;private set
    private fun resource(name: String)=checkNotNull(javaClass.getResourceAsStream("/assets/polyplus/shaders/adminvisuals/$name")){"Missing visual shader $name"}.bufferedReader().use {it.readText()}
    private fun source(name: String): String {
        var s=resource(name).replace("#extension GL_ARB_separate_shader_objects : require","")
        s=s.replace("layout(location = 0) in", "in")
        s=s.replace("#include <liquidbounce:effect/effect.glsl>",resource("effect.glsl"))
        s=s.replace("#include <minecraft:globals.glsl>","uniform float GameTime; uniform ivec3 CameraBlockPos; uniform vec3 CameraOffset;")
        s=s.replace(Regex("layout\\(std140\\) uniform EffectData \\{[\\s\\S]*?\\};"),"uniform vec4 Params0; uniform vec4 Params1; uniform vec4 Accent; uniform float Range; uniform float Opacity;")
        s=s.replace(Regex("layout\\(std140\\) uniform EffectView \\{[\\s\\S]*?\\};"),"uniform vec4 Right; uniform vec4 Up; uniform vec4 Forward; uniform vec4 Lens;")
        return s
    }
    private fun shader(kind: Int,source: String): Int {
        val id=glCreateShader(kind);glShaderSource(id,source);glCompileShader(id)
        if(glGetShaderi(id,GL_COMPILE_STATUS)==0){val error=glGetShaderInfoLog(id);glDeleteShader(id);error("Admin visual shader: $error")}
        return id
    }
    private fun program(name: String)=programs.getOrPut(name) {
        val vertex=shader(GL_VERTEX_SHADER,"#version 330\nout vec2 texCoord;void main(){vec2 p=vec2((gl_VertexID<<1)&2,gl_VertexID&2);texCoord=p;gl_Position=vec4(p*2.0-1.0,0,1);}")
        val fragment=shader(GL_FRAGMENT_SHADER,source(name));val id=glCreateProgram()
        try{glAttachShader(id,vertex);glAttachShader(id,fragment);glLinkProgram(id);check(glGetProgrami(id,GL_LINK_STATUS)!=0){glGetProgramInfoLog(id)}}finally{glDeleteShader(vertex);glDeleteShader(fragment)}
        id
    }
    private fun texture(w: Int,h: Int,depth: Boolean=false): Int {
        val id=glGenTextures();glBindTexture(GL_TEXTURE_2D,id)
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST)
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE)
        glTexImage2D(GL_TEXTURE_2D,0,if(depth)GL_DEPTH_COMPONENT32F else GL_RGBA8,w,h,0,if(depth)GL_DEPTH_COMPONENT else GL_RGBA,if(depth)GL_FLOAT else GL_UNSIGNED_BYTE,null as ByteBuffer?)
        return id
    }
    private fun create(w: Int,h: Int): Target {
        val tex=texture(w,h);val fbo=glGenFramebuffers();glBindFramebuffer(GL_FRAMEBUFFER,fbo)
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,tex,0)
        check(glCheckFramebufferStatus(GL_FRAMEBUFFER)==GL_FRAMEBUFFER_COMPLETE)
        return Target(fbo,tex,w,h)
    }
    private fun destroy(target: Target?){if(target!=null){glDeleteFramebuffers(target.fbo);glDeleteTextures(target.texture)}}
    fun begin(w: Int,h: Int,main: Int,needsSceneDepth: Boolean=false) {
        drawnModels=0;effectPasses=0
        region=null;glowRegion=null
        if(width!=w||height!=h) {
            destroy(mask);destroy(rows);destroy(field);if(sceneDepth!=0)glDeleteTextures(sceneDepth);if(entityDepth!=0)glDeleteTextures(entityDepth)
            width=w;height=h;mask=create(w,h);rows=create(w,h);field=create(w,h);sceneDepth=texture(w,h,true);entityDepth=texture(w,h,true)
        }
        if(vao==0)vao=glGenVertexArrays()
        glDisable(GL_SCISSOR_TEST);glColorMask(true,true,true,true)
        clear(mask!!.fbo,false)
        if(needsSceneDepth) {
            glBindFramebuffer(GL_READ_FRAMEBUFFER,main);glBindTexture(GL_TEXTURE_2D,sceneDepth)
            glCopyTexSubImage2D(GL_TEXTURE_2D,0,0,0,0,0,w,h)
        }
    }
    fun region(rect: FloatArray?,padding: Int=24) {
        region=rect?.let {
            val x=kotlin.math.floor(it[0].toDouble()).toInt()-padding
            val y=height-kotlin.math.ceil(it[3].toDouble()).toInt()-padding
            val right=kotlin.math.ceil(it[2].toDouble()).toInt()+padding
            val top=height-kotlin.math.floor(it[1].toDouble()).toInt()+padding
            intArrayOf(x.coerceAtLeast(0),y.coerceAtLeast(0),right.coerceAtMost(width),top.coerceAtMost(height))
        }
    }
    private fun scissor(rect: IntArray?) {
        if(rect==null){glDisable(GL_SCISSOR_TEST);return}
        glEnable(GL_SCISSOR_TEST);glScissor(rect[0],rect[1],(rect[2]-rect[0]).coerceAtLeast(0),(rect[3]-rect[1]).coerceAtLeast(0))
    }
    fun clear(fbo: Int,depth: Boolean) {
        glBindFramebuffer(GL_FRAMEBUFFER,fbo);glViewport(0,0,width,height);glDisable(GL_SCISSOR_TEST)
        glColorMask(true,true,true,true);glDepthMask(true);glClearColor(0f,0f,0f,0f)
        //? if >= 26.2
        glClearDepth(0.0)
        //? if < 26.2
        //glClearDepth(1.0)
        glClear(GL_COLOR_BUFFER_BIT or if(depth)GL_DEPTH_BUFFER_BIT else 0)
    }
    /** Only this rectangle is sampled by the following model composite. */
    fun clearModel(fbo: Int) {
        glBindFramebuffer(GL_FRAMEBUFFER,fbo);glViewport(0,0,width,height);scissor(region)
        glColorMask(true,true,true,true);glDepthMask(true);glClearColor(0f,0f,0f,0f)
        //? if >= 26.2
        glClearDepth(0.0)
        //? if < 26.2
        //glClearDepth(1.0)
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
    }
    private fun pass(name: String,fbo: Int,inputs: IntArray,blend: Boolean,uniforms: (Int)->Unit={}) {
        val id=program(name);glBindFramebuffer(GL_FRAMEBUFFER,fbo);glViewport(0,0,width,height)
        glDisable(GL_DEPTH_TEST);glDepthMask(false);glDisable(GL_CULL_FACE);scissor(region);glColorMask(true,true,true,true)
        // Distance-field passes store distances in alpha, including zero. Legacy
        // fixed-function alpha testing would discard their covered silhouette pixels.
        //? if = 1.8.9
        //glDisable(GL_ALPHA_TEST)
        if(blend){glEnable(GL_BLEND);glBlendEquationSeparate(GL_FUNC_ADD,GL_FUNC_ADD);glBlendFuncSeparate(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA,GL_ONE,GL_ONE_MINUS_SRC_ALPHA)}else glDisable(GL_BLEND)
        glUseProgram(id);glBindVertexArray(vao)
        for((i,tex)in inputs.withIndex()){glActiveTexture(GL_TEXTURE0+i);org.lwjgl.opengl.GL33.glBindSampler(i,0);glBindTexture(GL_TEXTURE_2D,tex)}
        glUniform1i(location(id,"InSampler"),0);uniforms(id);glDrawArrays(GL_TRIANGLES,0,3);effectPasses++
    }
    private fun color(id: Int,name: String,color: Int){glUniform4f(location(id,name),(color ushr 16 and 255)/255f,(color ushr 8 and 255)/255f,(color and 255)/255f,(color ushr 24)/255f)}
    fun model(main: Int,modelTexture: Int,modelFbo: Int,chams: ChamsSettings?,espColor: Int?,modelCount: Int=1) {
        drawnModels+=modelCount
        if(chams!=null) {
            val image=if(chams.mode=="Image")VisualImage.current(chams.imageFile) else null
            if(image==null)pass("copy.frag",main,intArrayOf(modelTexture),true)
            else {
                glBindFramebuffer(GL_READ_FRAMEBUFFER,modelFbo);glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,entityDepth)
                val r=region
                if(r==null)glCopyTexSubImage2D(GL_TEXTURE_2D,0,0,0,0,0,width,height)
                else glCopyTexSubImage2D(GL_TEXTURE_2D,0,r[0],r[1],r[0],r[1],(r[2]-r[0]).coerceAtLeast(0),(r[3]-r[1]).coerceAtLeast(0))
                pass("chams-image.frag",main,intArrayOf(modelTexture,entityDepth,sceneDepth,image.texture),true){id->
                    for((i,n)in listOf("entityColor","entityDepth","sceneDepth","image").withIndex())glUniform1i(location(id,n),i)
                    val m=chams.imageMapping(width,height,image.width,image.height)
                    glUniform4f(location(id,"imageMapping"),m[0],m[1],m[2],m[3])
                    glUniform1i(location(id,"repeatImage"),if(chams.mapping=="Repeat")1 else 0)
                    //? if >= 26.2
                    glUniform1i(location(id,"reversedDepth"),1)
                    //? if < 26.2
                    //glUniform1i(location(id,"reversedDepth"),0)
                    glActiveTexture(GL_TEXTURE3);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,if(chams.filtering=="Linear")GL_LINEAR else GL_NEAREST);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,if(chams.filtering=="Linear")GL_LINEAR else GL_NEAREST)
                }
            }
        }
        if(espColor!=null) {
            val r=region
            if(r!=null)glowRegion=glowRegion?.let {old->intArrayOf(minOf(old[0],r[0]),minOf(old[1],r[1]),maxOf(old[2],r[2]),maxOf(old[3],r[3]))}?:r.copyOf()
            pass("tint.frag",mask!!.fbo,intArrayOf(modelTexture),true){id->color(id,"Tint",espColor)}
        }
    }
    fun glow(main: Int,o: GlowSettings,camera: AimVector,rotation: Quaternionf,projection: org.joml.Matrix4f) {
        val v=o.values();val range=v.range(o.style)
        // Unwritten neighbors must remain "no silhouette", never last frame's
        // data, when the distance-field passes are restricted to a screen region.
        glDisable(GL_SCISSOR_TEST);glClearColor(0f,0f,0f,1f);glColorMask(true,true,true,true)
        glBindFramebuffer(GL_FRAMEBUFFER,rows!!.fbo);glClear(GL_COLOR_BUFFER_BIT)
        glBindFramebuffer(GL_FRAMEBUFFER,field!!.fbo);glClear(GL_COLOR_BUFFER_BIT)
        val padding=kotlin.math.ceil(range.toDouble()).toInt()+2
        region=glowRegion?.let {r->intArrayOf((r[0]-padding).coerceAtLeast(0),(r[1]-padding).coerceAtLeast(0),(r[2]+padding).coerceAtMost(width),(r[3]+padding).coerceAtMost(height))}
        fun uniforms(id: Int) {
            val p=v.params(o.style);glUniform4f(location(id,"Params0"),p[0],p[1],p[2],p[3]);glUniform4f(location(id,"Params1"),p[4],p[5],p[6],p[7])
            glUniform1f(location(id,"Range"),range);glUniform1f(location(id,"Opacity"),v.opacity);color(id,"Accent",TargetRenderingOptions.argb(v.accent))
            glUniform1f(location(id,"GameTime"),(System.currentTimeMillis()%1200000)/1200000f)
            fun axis(name: String,p: Vector3f){rotation.transform(p);glUniform4f(location(id,name),p.x,p.y,p.z,0f)}
            axis("Right",Vector3f(1f,0f,0f));axis("Up",Vector3f(0f,1f,0f));axis("Forward",Vector3f(0f,0f,-1f))
            val lens=org.joml.Matrix4f(projection).mul(org.joml.Matrix4f().rotation(rotation))
            glUniform4f(location(id,"Lens"),1f/lens.m00().coerceAtLeast(.001f),1f/lens.m11().coerceAtLeast(.001f),0f,0f)
            glUniform3i(location(id,"CameraBlockPos"),kotlin.math.floor(camera.x).toInt(),kotlin.math.floor(camera.y).toInt(),kotlin.math.floor(camera.z).toInt())
            glUniform3f(location(id,"CameraOffset"),-(camera.x%1).toFloat(),-(camera.y%1).toFloat(),-(camera.z%1).toFloat())
        }
        pass("field_rows.frag",rows!!.fbo,intArrayOf(mask!!.texture),false,::uniforms)
        pass("field_columns.frag",field!!.fbo,intArrayOf(rows!!.texture),false,::uniforms)
        pass(if(o.style=="Vanilla")"vanilla.frag" else "styles/${o.style.lowercase()}.frag",main,intArrayOf(field!!.texture),true,::uniforms)
    }
    fun close() {
        destroy(mask);destroy(rows);destroy(field);mask=null;rows=null;field=null
        if(sceneDepth!=0)glDeleteTextures(sceneDepth);if(entityDepth!=0)glDeleteTextures(entityDepth);sceneDepth=0;entityDepth=0
        if(vao!=0)glDeleteVertexArrays(vao);vao=0
        programs.values.forEach(::glDeleteProgram);programs.clear();locations.clear();width=0;height=0;VisualImage.close()
    }
}
