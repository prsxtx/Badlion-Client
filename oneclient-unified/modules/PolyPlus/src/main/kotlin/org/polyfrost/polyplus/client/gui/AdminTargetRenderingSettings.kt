@file:OptIn(org.polyfrost.oneconfig.api.ui.v1.ExperimentalOneConfigUiApi::class)
package org.polyfrost.polyplus.client.gui

import androidx.compose.runtime.*
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.badlion.client.AdminFeatures
import org.polyfrost.oneconfig.api.ui.v1.api.TinyFdApi
import org.polyfrost.oneconfig.api.ui.v1.components.Chip
import org.polyfrost.oneconfig.api.ui.v1.theme.OneConfigTheme
import org.polyfrost.polyplus.client.admin.aiming.AdminTargetTextures
import org.polyfrost.polyplus.client.admin.aiming.TargetRenderingOptions

@Composable internal fun AdminTargetRenderingSettings(root: TargetRenderingOptions,changed: ()->Unit) {
    val form=AdminOptionForm(root,changed)
    var expanded by remember {mutableStateOf(false)}
    form.title("Target rendering")
    form.toggle("Target rendering","enabled")
    Chip("Appearance settings",selected=expanded) {expanded=!expanded}
    if(!expanded)return
    form.choice("Mode","mode",TargetRenderingOptions.MODES)
    @Composable fun color(label: String,path: String)=form.text("$label (#AARRGGBB)",path,9)
    @Composable fun height(path: String,h: TargetRenderingOptions.Height) {
        form.choice("Height mode","$path.mode",TargetRenderingOptions.HEIGHT_MODES)
        when(h.mode) {
            "Feet"->form.number("Offset","$path.feetOffset",-1.0,1.0)
            "Top"->form.number("Offset","$path.topOffset",-1.0,1.0)
            "Relative"->form.number("Height","$path.relative",-.5,1.5)
            "Animated"->{
                form.number("Speed","$path.speed",.01,1.0);form.number("Height multiplier","$path.multiplier",.1,1.0)
                form.number("Height offset","$path.offset",0.0,2.0);form.number("Glow offset","$path.glowOffset",-3.1,3.1)
            }
        }
    }
    when(root.mode) {
        "Legacy"->{
            form.number("Size","legacy.size",.1,2.0);form.number("Height","legacy.height",.02,2.0)
            form.number("Extra Y offset","legacy.extraYOffset",0.0,1.0);color("Color","legacy.color")
        }
        "Circle"->{
            form.number("Radius","circle.radius",.1,2.0);form.number("Inner radius","circle.innerRadius",0.0,2.0)
            color("Outer color","circle.outerColor");color("Inner color","circle.innerColor");color("Outline","circle.outlineColor")
            height("circle.height",root.circle.height)
        }
        "GlowingCircle"->{
            form.number("Radius","glowingCircle.radius",.1,2.0);form.number("Glow height","glowingCircle.glowHeight",-1.0,1.0)
            color("Outer color","glowingCircle.outerColor");color("Glow color","glowingCircle.glowColor");color("Outline","glowingCircle.outlineColor")
            height("glowingCircle.height",root.glowingCircle.height)
        }
        "Image"->{
            form.choice("Source","image.source",listOf("Custom","Builtin"))
            if(root.image.source=="Builtin")form.choice("Preset","image.preset",listOf("Marker1","Marker2")) else {
                form.text("PNG / JPG file","image.file")
                val scope=rememberCoroutineScope();var choosing by remember {mutableStateOf(false)}
                Chip(if(choosing)"Choosing..." else "Choose image",selected=false) {
                    if(!choosing&&AdminFeatures.enabled()) {choosing=true;scope.launch {
                        try {val file=withContext(Dispatchers.IO) {TinyFdApi.getInstance().openFileSelector("Choose target image",null,arrayOf("*.png","*.jpg","*.jpeg"),"PNG / JPG images")}
                            if(file!=null&&AdminFeatures.enabled()) {root.image.file=file.toString();changed()}
                        }finally{choosing=false}
                    }}
                }
                AdminTargetTextures.error?.let {SocialText(it,color=OneConfigTheme.current.textColorSecondary,fontSize=12.sp)}
            }
            form.number("Scale X","image.scaleX",-Float.MAX_VALUE.toDouble(),Float.MAX_VALUE.toDouble())
            form.number("Scale Y","image.scaleY",-Float.MAX_VALUE.toDouble(),Float.MAX_VALUE.toDouble())
            color("Color modulator","image.color")
            form.number("Rotation period (ms)","image.rotate.period",10.0,20000.0);form.toggle("Symmetric rotation","image.rotate.symmetric")
            form.number("Curve tension","image.rotate.tension",0.0,1.0);form.curve("image.rotate.points")
            height("image.height",root.image.height)
        }
        "Ghost"->{color("Color","ghost.color");form.number("Size","ghost.size",.4,.7);form.number("Length","ghost.length",15.0,40.0)}
        "Hearts"->{
            color("Color","hearts.color");form.toggle("Dynamic count","hearts.dynamicCount")
            form.number("Heart count","hearts.heartCount",1.0,32.0);form.number("Y offset","hearts.yOffset",-1.0,3.0)
            form.number("Size","hearts.size",.05,1.0);form.number("Orbit radius","hearts.orbitRadius",.1,1.0)
            form.number("Orbit speed (degrees/s)","hearts.orbitSpeed",-360.0,360.0)
            form.number("Squeeze strength","hearts.squeezeStrength",0.0,1.0);form.number("Squeeze speed","hearts.squeezeSpeed",1.0,4.0)
            form.toggle("Can be covered","hearts.canBeCovered")
        }
        "Text2D"->{
            form.number("Scale","text.scale",.01,10.0);form.toggle("Shadow","text.shadow");color("Color","text.color")
            form.lines("text.lines");height("text.height",root.text.height)
        }
        "Arrow"->{color("Color","arrow.color");color("Outline","arrow.outlineColor");form.number("Size","arrow.size",.5,20.0)}
    }
}
