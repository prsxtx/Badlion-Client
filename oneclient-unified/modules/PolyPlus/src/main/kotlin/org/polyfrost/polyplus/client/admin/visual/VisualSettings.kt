/* LiquidBounce 0.43.0 ModuleESP/ModuleChams/ShaderStyle adapters.
 * Copyright (c) 2015-2026 CCBlueX. SPDX-License-Identifier: GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin.visual

import org.polyfrost.polyplus.client.admin.aiming.TargetRenderingOptions
import kotlin.math.*

class VisualTargetsSettings {
    var types: Set<String> = setOf("Players", "Hostile", "Angerable", "WaterCreature", "Passive", "Invisible", "Friends")
    var maximumDistance = 128f
    fun validate() { require(TYPES.containsAll(types)); require(maximumDistance.isFinite() && maximumDistance in 1f..512f) }
    companion object { val TYPES=listOf("Players","Hostile","Angerable","WaterCreature","Passive","ArmorStand","Invisible","Dead","Sleeping","Friends","Self") }
}
class ChamsSettings {
    var mode="Normal"
    var imageFile=""
    var mapping="Repeat"
    var filtering="Nearest"
    var tileWidth=256
    var offsetX=0f
    var offsetY=0f
    var targets=VisualTargetsSettings()
    fun validate() {
        require(mode in listOf("Normal","Image") && mapping in listOf("Repeat","Stretch","Cover") && filtering in listOf("Nearest","Linear"))
        require(tileWidth in 16..2048 && offsetX.isFinite() && offsetY.isFinite() && abs(offsetX)<=1e6f && abs(offsetY)<=1e6f)
        require(imageFile.length<=4096);targets.validate()
    }
    fun imageMapping(w: Int,h: Int,iw: Int,ih: Int): FloatArray {
        require(w>0&&h>0&&iw>0&&ih>0)
        val width: Float;val height: Float
        when(mapping) {
            "Repeat"->{width=tileWidth.toFloat();height=width*ih/iw}
            "Cover"->{val scale=max(w.toFloat()/iw,h.toFloat()/ih);width=iw*scale;height=ih*scale}
            else->{width=w.toFloat();height=h.toFloat()}
        }
        return floatArrayOf(width,height,offsetX+(if(mapping=="Cover")(w-width)*.5f else 0f),offsetY+(if(mapping=="Cover")(h-height)*.5f else 0f))
    }
}
class EspSettings {
    var mode="Glow"
    var targets=VisualTargetsSettings()
    var objects: Set<String> = emptySet()
    var objectColor="#64FFFFFF"
    var colorMode="Distance"
    var color="#64FFFFFF"
    var invisibleColor="#FFFFA500"
    var friendColor="#FF00FF00"
    var healthAlpha=255
    var distanceSaturation=1f
    var distanceBrightness=1f
    var distanceAlpha=1f
    var distanceHue=listOf(HuePoint(0f,0f),HuePoint(100f,120f),HuePoint(200f,120f))
    var expand=.05f
    var outline=true
    var mergeIntersecting=false
    var outlineThickness=1f
    var corner=false
    var gap=50f
    var border=true
    var borderThickness=1f
    var fill=true
    var healthBar=true
    var healthSpacing=2f
    var legacyScale=.1f
    var legacyYOffset=0f
    var legacyBackgroundAlpha=150
    var glow=GlowSettings()
    fun validate() {
        require(mode in listOf("Box","2D","Legacy2D","Glow"));targets.validate()
        require(listOf("EndCrystals","Projectiles","Vehicles").containsAll(objects))
        require(colorMode in listOf("Distance","Health","Static","Rainbow"))
        listOf(objectColor,color,invisibleColor,friendColor).forEach {TargetRenderingOptions.argb(it)}
        require(healthAlpha in 0..255 && legacyBackgroundAlpha in 0..255)
        fun bound(v: Float,lo: Float,hi: Float){require(v.isFinite()&&v in lo..hi)}
        bound(distanceSaturation,0f,1f);bound(distanceBrightness,0f,1f);bound(distanceAlpha,0f,1f)
        bound(expand,0f,.5f);bound(outlineThickness,1f,9f);bound(gap,1f,100f);bound(borderThickness,1f,9f)
        bound(healthSpacing,0f,32f);bound(legacyScale,.02f,.3f);bound(legacyYOffset,-1f,1f)
        require(distanceHue.size in 2..128 && distanceHue.zipWithNext().all {(a,b)->a.distance<b.distance})
        distanceHue.forEach {bound(it.distance,0f,200f);bound(it.hue,0f,360f)}
        glow.validate()
    }
    data class HuePoint(var distance: Float=0f,var hue: Float=0f)
    fun hue(distance: Float): Float {
        val points=distanceHue
        if(distance<=points.first().distance)return points.first().hue
        for((a,b)in points.zipWithNext())if(distance<=b.distance)return a.hue+(b.hue-a.hue)*(distance-a.distance)/(b.distance-a.distance)
        return points.last().hue
    }
}
/** Each style retains its own values when switching styles. Parameters follow upstream EffectData. */
class GlowSettings {
    var style="Smooth"
    var vanilla=GlowStyleValues()
    var smooth=GlowStyleValues().apply {fill=.12f;radius=6f;falloff=1.6f;intensity=1f}
    var outline=GlowStyleValues().apply {fill=0f;width=2f;softness=1f;glowRadius=6f;glowIntensity=.35f}
    var neon=GlowStyleValues().apply {fill=.08f;coreMix=.7f;coreWidth=1.5f;bloomRadius=12f;bloomIntensity=1.2f;pulseSpeed=.5f;pulseAmount=.25f}
    var rainbow=GlowStyleValues().apply {fill=.1f;width=2f;glowRadius=6f;glowIntensity=.5f;speed=.35f;spread=400f;saturation=.85f}
    var ripple=GlowStyleValues().apply {fill=.08f;reach=28f;spacing=10f;ringWidth=2f;speed=16f;edgeWidth=1.5f}
    var hologram=GlowStyleValues().apply {fill=.18f;stripes=.55f;spacing=6f;angle=90f;speed=1f;edgeWidth=1.5f;flicker=.15f}
    var halftone=GlowStyleValues().apply {fill=0f;reach=12f;cellSize=5f;dotScale=.9f;edgeWidth=1f}
    var chromatic=GlowStyleValues().apply {fill=.08f;width=2f;split=3f;speed=1.5f;tint=.3f;glowRadius=3f}
    var aura=GlowStyleValues().apply {fill=.1f;radius=6f;height=16f;sway=3f;scale=10f;speed=1.5f;intensity=1.2f;heat=.3f}
    fun values(): GlowStyleValues=when(style){"Vanilla"->vanilla;"Outline"->outline;"Neon"->neon;"Rainbow"->rainbow;"Ripple"->ripple;"Hologram"->hologram;"Halftone"->halftone;"Chromatic"->chromatic;"Aura"->aura;else->smooth}
    fun validate(){require(style in STYLES);for(name in STYLES)for(field in fields(name)) {
        val v=javaClass.getDeclaredField(name.lowercase()).apply {isAccessible=true}.get(this) as GlowStyleValues
        val value=(v.javaClass.getDeclaredField(field.name).apply {isAccessible=true}.get(v) as Number).toFloat()
        require(value.isFinite()&&value in field.min..field.max)
    };listOf(vanilla,smooth,outline,neon,rainbow,ripple,hologram,halftone,chromatic,aura).forEach {TargetRenderingOptions.argb(it.accent)}}
    data class Field(val name: String,val min: Float,val max: Float)
    companion object {
        val STYLES=listOf("Vanilla","Smooth","Outline","Neon","Rainbow","Ripple","Hologram","Halftone","Chromatic","Aura")
        fun fields(style: String): List<Field> {
            fun f(n: String,a: Float,b: Float)=Field(n,a,b)
            val specific=when(style) {
                "Vanilla"->emptyList()
                "Smooth"->listOf(f("radius",1f,32f),f("falloff",.5f,4f),f("intensity",0f,2f))
                "Outline"->listOf(f("width",.5f,8f),f("softness",.1f,4f),f("glowRadius",0f,24f),f("glowIntensity",0f,1f))
                "Neon"->listOf(f("coreMix",0f,1f),f("coreWidth",.5f,6f),f("bloomRadius",1f,32f),f("bloomIntensity",0f,3f),f("pulseSpeed",0f,4f),f("pulseAmount",0f,1f))
                "Rainbow"->listOf(f("width",.5f,8f),f("glowRadius",0f,24f),f("glowIntensity",0f,1f),f("speed",-2f,2f),f("spread",50f,2000f),f("saturation",0f,1f),f("entityMix",0f,1f))
                "Ripple"->listOf(f("reach",4f,64f),f("spacing",3f,32f),f("ringWidth",.5f,8f),f("speed",-64f,64f),f("edgeWidth",0f,6f))
                "Hologram"->listOf(f("stripes",0f,1f),f("spacing",2f,32f),f("angle",0f,180f),f("speed",-8f,8f),f("edgeWidth",.5f,6f),f("flicker",0f,1f))
                "Halftone"->listOf(f("reach",2f,48f),f("cellSize",3f,24f),f("dotScale",.2f,1.5f),f("edgeWidth",0f,4f))
                "Chromatic"->listOf(f("width",.5f,8f),f("split",0f,12f),f("speed",-8f,8f),f("tint",0f,1f),f("glowRadius",0f,16f))
                else->listOf(f("radius",2f,32f),f("height",0f,48f),f("sway",0f,16f),f("scale",4f,64f),f("speed",0f,6f),f("intensity",0f,3f),f("heat",0f,1f))
            }
            return if(style=="Vanilla")specific else listOf(f("opacity",0f,1f),f("fill",0f,1f))+specific
        }
    }
}
class GlowStyleValues {
    var opacity=1f;var fill=0f;var accent="#FFFFFFFF"
    var radius=6f;var falloff=1.6f;var intensity=1f;var width=2f;var softness=1f;var glowRadius=6f;var glowIntensity=.35f
    var coreMix=.7f;var coreWidth=1.5f;var bloomRadius=12f;var bloomIntensity=1.2f;var pulseSpeed=.5f;var pulseAmount=.25f
    var speed=.35f;var spread=400f;var saturation=.85f;var entityMix=0f;var reach=28f;var spacing=10f;var ringWidth=2f;var edgeWidth=1.5f
    var stripes=.55f;var angle=90f;var flicker=.15f;var cellSize=5f;var dotScale=.9f;var split=3f;var tint=.3f
    var height=16f;var sway=3f;var scale=10f;var heat=.3f
    fun range(style: String)=when(style){"Vanilla"->2f;"Smooth"->radius;"Outline"->width+glowRadius+softness;"Neon"->max(coreWidth,bloomRadius*2);"Rainbow"->width+glowRadius;"Ripple"->reach;"Hologram"->edgeWidth+8;"Halftone"->reach+cellSize;"Chromatic"->width+glowRadius+split;else->radius+height+sway}.coerceIn(1f,64f)
    fun params(style: String): FloatArray=when(style) {
        "Smooth"->floatArrayOf(radius,falloff,intensity,fill)
        "Outline"->floatArrayOf(width,softness,glowRadius,glowIntensity,fill)
        "Neon"->floatArrayOf(coreWidth,bloomRadius,bloomIntensity,fill,coreMix,pulseSpeed,pulseAmount)
        "Rainbow"->floatArrayOf(width,glowRadius,glowIntensity,fill,speed,spread,saturation,entityMix)
        "Ripple"->floatArrayOf(spacing,ringWidth,speed,edgeWidth,fill)
        "Hologram"->floatArrayOf(spacing,cos(Math.toRadians(angle.toDouble())).toFloat(),sin(Math.toRadians(angle.toDouble())).toFloat(),speed,stripes,fill,edgeWidth,flicker)
        "Halftone"->floatArrayOf(cellSize,dotScale,fill,edgeWidth)
        "Chromatic"->floatArrayOf(width,split,speed,tint,glowRadius,fill)
        "Aura"->floatArrayOf(radius,height,sway,scale,speed,intensity,heat,fill)
        else->floatArrayOf(2f,1f,0f,0f,0f)
    }.copyOf(8)
}
