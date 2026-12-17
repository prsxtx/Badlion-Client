/* Chams/ESP native extraction and model compositing. LiquidBounce adapter, GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin.visual

import org.joml.Matrix4f
import org.joml.Quaternionf
import org.polyfrost.polyplus.client.admin.*
import org.polyfrost.polyplus.client.admin.aiming.*
import org.polyfrost.polyplus.client.admin.combat.NativeTargetSelector
import org.polyfrost.polyplus.client.admin.inventory.AutoToolPlatform
import org.lwjgl.opengl.GL11.*
import org.lwjgl.opengl.GL30.*

object NativeVisualRenderer {
    data class RenderModel(val model: VisualModels.Model,val chams: Boolean,val espColor: Int?)
    data class Frame(val world: Any?=null,val camera: AimVector=AimVector.ZERO,val rotation: Quaternionf=Quaternionf(),val projection: Matrix4f=Matrix4f(),
        val boxes: List<VisualGeometry.Box> = emptyList(),val models: List<RenderModel> = emptyList(),val quads: List<MarkerQuad> = emptyList(),
        val hud: List<VisualGeometry.Rect> = emptyList())
    @Volatile private var frame=Frame()
    private var usedGpu=false
    private var failed=false
    var lastModelCount=0;private set
    var lastEffectPasses=0;private set
    fun active()=AdminChams.active()||AdminESP.active()
    private fun valid(f: Frame)=active()&&f.world===AutoToolPlatform.world()
    fun maintain() {
        if(!active()||frame.world!==AutoToolPlatform.world()) {
            lastModelCount=0;lastEffectPasses=0
            if(usedGpu)close()
            frame=Frame()
        }
    }
    fun collect(partial: Float,camera: AimVector,rotation: Quaternionf,projection: Matrix4f): List<MarkerQuad> {
        val espActive=AdminESP.active();val chamsActive=AdminChams.active()
        if(!espActive&&!chamsActive){frame=Frame();return emptyList()}
        val esp=EspOptions.snapshot();val chams=ChamsOptions.snapshot()
        val boxes=ArrayList<VisualGeometry.Box>();val models=ArrayList<RenderModel>();val quads=ArrayList<MarkerQuad>()
        val now=System.currentTimeMillis()
        for(entity in VisualTargets.entities()) {
            val position=VisualTargets.position(entity,partial)
            val showChams=chamsActive&&VisualTargets.accepts(entity,chams.targets,camera)
            val showEsp=espActive&&(VisualTargets.accepts(entity,esp.targets,camera)||
                VisualTargets.espObject(entity,esp)&&position.distanceToSqr(camera)<esp.targets.maximumDistance.toDouble()*esp.targets.maximumDistance)
            if(!showChams&&!showEsp)continue
            val color=if(showEsp)VisualTargets.color(entity,esp,camera,now) else 0
            val box=NativeTargetSelector.box(entity).move(position-NativeTargetSelector.position(entity)).inflate(if(esp.mode in listOf("Box","2D"))esp.expand.toDouble() else 0.0)
            if(showEsp)when(esp.mode) {
                "Box","2D"->boxes+=VisualGeometry.Box(box,color,VisualTargets.health(entity),VisualTargets.maxHealth(entity))
                "Legacy2D"->quads+=VisualGeometry.legacy(position,box.height,rotation,esp,color)
            }
            if(showChams||showEsp&&esp.mode=="Glow") {
                // Reject models wholly behind the camera/outside the screen. Occluded models are retained.
                if(VisualGeometry.project(box,camera,projection,1024,1024)!=null)
                    models+=RenderModel(VisualModels.capture(entity,partial),showChams,if(showEsp&&esp.mode=="Glow")color else null)
            }
        }
        if(espActive&&esp.mode=="Box")for(box in if(esp.mergeIntersecting)VisualGeometry.merge(boxes) else boxes)quads+=VisualGeometry.box(box.bounds,box.color,esp.outline)
        val hud=if(espActive&&esp.mode=="2D") {
            val mc=net.minecraft.client.Minecraft.getInstance()
            //? if > 1.8.9 {
            val w=mc.window.guiScaledWidth;val h=mc.window.guiScaledHeight;val scale=mc.window.width.toFloat()/w
            //?} else {
            /*val window=net.minecraft.client.render.Window(mc);val w=window.width;val h=window.height;val scale=mc.width.toFloat()/w
            *///?}
            boxes.flatMap {b->VisualGeometry.project(b.bounds,camera,projection,w,h)?.let {VisualGeometry.screen(b,it,esp,scale)}?:emptyList()}
        }else emptyList()
        frame=Frame(AutoToolPlatform.world(),camera,Quaternionf(rotation),Matrix4f(projection),boxes,models,quads,hud)
        return quads
    }
    fun screen(): List<VisualGeometry.Rect> {
        val f=frame
        return if(AdminESP.active()&&valid(f))f.hud else emptyList()
    }
    @JvmStatic fun isVulkan(): Boolean {
        //? if >= 1.21.11
        return org.polyfrost.oneconfig.internal.ui.GpuBackend.isVulkan
        //? if < 1.21.11
        //return false
    }
    @JvmStatic fun render() {
        val f=frame
        if(!valid(f)||f.models.isEmpty()) {
            lastModelCount=0;lastEffectPasses=0
            if(usedGpu&&!active())close()
            return
        }
        if(VisualModels.capturing)return
        if(failed)return
        var saved: VisualGlState?=null
        try {
            val main=VisualModels.main()
            //? if >= 1.21.11 {
            if(isVulkan()) {
                usedGpu=true;VisualGpu.render(f,main);lastModelCount=VisualGpu.drawnModels;lastEffectPasses=VisualGpu.effectPasses;return
            }
            //?}
            val mainFbo=VisualModels.fbo(main)
            if(mainFbo<0)return
            saved=VisualGlState()
            // Resource setup changes raw texture bindings as well. Restore the host's
            // bindings/cache before the first native entity draw, not just at frame end.
            val chams=ChamsOptions.snapshot();val esp=EspOptions.snapshot()
            val setupState=VisualGlState()
            val target=try {
                val target=VisualModels.target(main.width,main.height)
                if(VisualModels.fbo(target)<0)return
                usedGpu=true;VisualGl.begin(main.width,main.height,mainFbo,chams.mode=="Image"&&f.models.any {it.chams})
                target
            }finally{setupState.restore()}
            val targetFbo=VisualModels.fbo(target)
            // Legacy model state can be restored repeatedly without pushing/popping
            // attribute stacks or querying the driver again for every avatar.
            //? if = 1.8.9
            //val reusableModelState=VisualGlState(false)
            //? if = 1.8.9
            //VisualModels.batchOwnsLegacyState=true
            val chamsActive=AdminChams.active();val espActive=AdminESP.active()&&esp.mode=="Glow"
            var start=0
            while(start<f.models.size) {
                if(!valid(f))break
                val entry=f.models[start]
                val drawChams=entry.chams&&chamsActive
                val drawEsp=entry.espColor.takeIf {espActive}
                if(!drawChams&&drawEsp==null){start++;continue}
                // Adjacent models with the same effect can share one depth buffer,
                // clear and composite. Different colors retain their original order.
                var end=start+1
                while(end<f.models.size&&(f.models[end].chams&&chamsActive)==drawChams&&
                    f.models[end].espColor.takeIf {espActive}==drawEsp)end++
                var region: FloatArray?=null
                for(i in start until end) {
                    val model=f.models[i].model
                    val bounds=NativeTargetSelector.box(model.entity)
                        .move(model.position-NativeTargetSelector.position(model.entity)).inflate(.5)
                    VisualGeometry.project(bounds,f.camera,f.projection,main.width,main.height)?.let {rect->
                        val previous=region
                        region=if(previous==null)rect else floatArrayOf(minOf(previous[0],rect[0]),minOf(previous[1],rect[1]),maxOf(previous[2],rect[2]),maxOf(previous[3],rect[3]))
                    }
                }
                VisualGl.region(region)
                // A composite leaves its fullscreen shader/VAO active. Legacy model
                // display-list compilation uses client arrays and must never inherit
                // that VAO (null vertex pointers can crash the native graphics driver).
                // Keep each capture balanced: legacy StoredGLState uses an attrib stack.
                //? if = 1.8.9 {
                /*val modelState=reusableModelState
                *///?} else {
                val modelState=VisualGlState()
                //?}
                try {
                    VisualGl.clearModel(targetFbo)
                    for(i in start until end)VisualModels.render(f.models[i].model,f.camera,f.rotation,target)
                    VisualGl.model(mainFbo,VisualModels.texture(target),targetFbo,if(drawChams)chams else null,drawEsp,end-start)
                }finally{modelState.restore()}
                start=end
            }
            if(AdminESP.active()&&esp.mode=="Glow"&&f.models.any {it.espColor!=null})VisualGl.glow(mainFbo,esp.glow,f.camera,f.rotation,f.projection)
            lastModelCount=VisualGl.drawnModels;lastEffectPasses=VisualGl.effectPasses
        } catch(error: Throwable) {
            failed=true
            org.slf4j.LoggerFactory.getLogger("badlion/admin-visuals").error("Admin visual rendering failed",error)
            AdminChams.reset();AdminESP.reset()
        }finally{
            //? if = 1.8.9
            //VisualModels.batchOwnsLegacyState=false
            saved?.restore()
        }
    }
    fun close() {
        lastModelCount=0;lastEffectPasses=0;if(!usedGpu)return
        //? if >= 1.21.11 {
        if(isVulkan()){VisualGpu.close();VisualModels.close();usedGpu=false;frame=Frame();failed=false;return}
        //?}
        val saved=VisualGlState();try {VisualModels.close();VisualGl.close();usedGpu=false;frame=Frame();failed=false}finally{saved.restore()}
    }
}
