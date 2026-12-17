@file:OptIn(org.polyfrost.oneconfig.api.ui.v1.ExperimentalOneConfigUiApi::class)
package org.polyfrost.polyplus.client.gui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.badlion.client.AdminFeatures
import org.polyfrost.oneconfig.api.ui.v1.components.Chip
import org.polyfrost.oneconfig.api.ui.v1.theme.OneConfigTheme
import org.polyfrost.polyplus.client.admin.*
import org.polyfrost.polyplus.client.admin.visual.*
import org.polyfrost.polyplus.client.gui.wardrobe.WardrobeTextField

@Composable private fun VisualCard(name: String,description: String,read: ()->Boolean,enable: (Boolean)->Unit,content: @Composable ()->Unit) {
    val theme=OneConfigTheme.current
    var expanded by remember {mutableStateOf(false)};var enabled by remember {mutableStateOf(read())}
    LaunchedEffect(Unit){while(true){enabled=read();delay(100)}}
    Column(Modifier.fillMaxWidth().background(theme.componentBackground,ppShape(8.dp)).border(1.dp,theme.borderColor,ppShape(8.dp)).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            SocialText(name,fontSize=17.sp,color=theme.textColor)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Chip(if(enabled)"Enabled" else "Disabled",selected=enabled){if(AdminFeatures.enabled()){enable(!enabled);enabled=read()}}
                Chip("Settings",selected=expanded){expanded=!expanded}
            }
        }
        SocialText(description,color=theme.textColorSecondary,fontSize=12.sp)
        AdminBindControls(name)
        if(expanded)content()
    }
}
@Composable internal fun ChamsSettingsCard() {
    val settings=remember {ChamsOptions.draft()};var revision by remember {mutableIntStateOf(0)};var status by remember {mutableStateOf("")}
    @Suppress("UNUSED_VARIABLE")val observed=revision
    val form=AdminOptionForm(settings){revision++;status="Unsaved changes"}
    VisualCard("Chams","Render entity models through blocks.",{AdminChams.enabled},AdminChams::setEnabled) {
        form.choice("Mode","mode",listOf("Normal","Image"))
        if(settings.mode=="Image") {
            form.text("PNG/JPG image file","imageFile")
            form.choice("Mapping","mapping",listOf("Repeat","Stretch","Cover"))
            form.choice("Filtering","filtering",listOf("Nearest","Linear"))
            if(settings.mapping=="Repeat")form.number("Tile width (px)","tileWidth",16.0,2048.0)
            form.number("Offset X (px)","offsetX",-1000000.0,1000000.0);form.number("Offset Y (px)","offsetY",-1000000.0,1000000.0)
            SocialText("Image replaces covered parts; visible parts keep their normal texture. Empty file uses Normal.",fontSize=11.sp,color=OneConfigTheme.current.textColorSecondary)
        }
        visualTargets(form)
        Chip("Save settings",selected=false){status=runCatching {if(ChamsOptions.save(settings))"Saved" else "Admin confirmation required"}.getOrElse {"Check values and image path"}}
        if(status.isNotEmpty())SocialText(status,fontSize=12.sp,color=OneConfigTheme.current.textColorSecondary)
    }
}
@Composable private fun visualTargets(form: AdminOptionForm) {
    form.multi("Visual targets","targets.types",VisualTargetsSettings.TYPES)
    form.number("Maximum distance","targets.maximumDistance",1.0,512.0)
}
@Composable internal fun EspSettingsCard() {
    val settings=remember {EspOptions.draft()};var revision by remember {mutableIntStateOf(0)};var status by remember {mutableStateOf("")}
    @Suppress("UNUSED_VARIABLE")val observed=revision
    val form=AdminOptionForm(settings){revision++;status="Unsaved changes"}
    VisualCard("ESP","Highlight entities with boxes, screen markers or model glow.",{AdminESP.enabled},AdminESP::setEnabled) {
        form.choice("Mode","mode",listOf("Box","2D","Legacy2D","Glow"))
        visualTargets(form);form.multi("Objects","objects",listOf("EndCrystals","Projectiles","Vehicles"));form.text("Object color (ARGB)","objectColor",9)
        form.choice("Color mode","colorMode",listOf("Distance","Health","Static","Rainbow"))
        when(settings.colorMode) {
            "Static"->form.text("Color (ARGB)","color",9)
            "Health"->form.number("Alpha","healthAlpha",0.0,255.0)
            "Distance"->{
                form.number("Saturation","distanceSaturation",0.0,1.0);form.number("Brightness","distanceBrightness",0.0,1.0);form.number("Alpha","distanceAlpha",0.0,1.0)
                for((i,point)in settings.distanceHue.withIndex()) {
                    form.title("Hue point ${i+1}")
                    val child=AdminOptionForm(point){revision++};child.number("Distance","distance",0.0,200.0);child.number("Hue","hue",0.0,360.0)
                    if(settings.distanceHue.size>2)Chip("Remove point",selected=false){settings.distanceHue=settings.distanceHue.filterIndexed {index,_->index!=i};revision++}
                }
                Chip("Add hue point",selected=false){if(AdminFeatures.enabled()&&settings.distanceHue.size<128){settings.distanceHue=(settings.distanceHue+EspSettings.HuePoint(150f,120f)).sortedBy {it.distance};revision++}}
            }
        }
        form.text("Invisible color (ARGB)","invisibleColor",9);form.text("Friends color (ARGB)","friendColor",9)
        if(settings.mode in listOf("Box","2D"))form.number("Expand","expand",0.0,.5)
        when(settings.mode) {
            "Box"->{form.toggle("Outline","outline");form.toggle("Merge intersecting","mergeIntersecting")}
            "2D"->{
                form.toggle("Outline","outline");if(settings.outline)form.number("Outline thickness (px)","outlineThickness",1.0,9.0)
                form.toggle("Corner","corner");if(settings.corner)form.number("Gap (%)","gap",1.0,100.0)
                form.toggle("Border","border");if(settings.border)form.number("Border thickness (px)","borderThickness",1.0,9.0)
                form.toggle("Fill","fill");form.toggle("Health bar","healthBar");if(settings.healthBar)form.number("Health spacing (px)","healthSpacing",0.0,32.0)
            }
            "Legacy2D"->{form.number("Scale","legacyScale",.02,.3);form.number("Y offset","legacyYOffset",-1.0,1.0);form.number("Background alpha","legacyBackgroundAlpha",0.0,255.0)}
            "Glow"->{
                form.choice("Style","glow.style",GlowSettings.STYLES)
                for(field in GlowSettings.fields(settings.glow.style))form.number(field.name.replaceFirstChar {it.uppercase()},"glow.${settings.glow.style.lowercase()}.${field.name}",field.min.toDouble(),field.max.toDouble())
                if(settings.glow.style in listOf("Neon","Hologram"))form.text(if(settings.glow.style=="Neon")"Core color (ARGB)" else "Stripe color (ARGB)","glow.${settings.glow.style.lowercase()}.accent",9)
            }
        }
        Chip("Save settings",selected=false){status=runCatching {if(EspOptions.save(settings))"Saved" else "Admin confirmation required"}.getOrElse {"Check ranges, colors and ascending hue points"}}
        if(status.isNotEmpty())SocialText(status,fontSize=12.sp,color=OneConfigTheme.current.textColorSecondary)
    }
}
