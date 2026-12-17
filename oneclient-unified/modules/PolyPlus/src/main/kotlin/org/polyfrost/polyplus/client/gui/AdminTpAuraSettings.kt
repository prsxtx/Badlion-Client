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
import org.polyfrost.polyplus.client.admin.AdminTpAura
import org.polyfrost.polyplus.client.admin.TpAuraOptions
import org.polyfrost.polyplus.client.admin.combat.TargetSelectorOptions

@Composable internal fun TpAuraSettingsCard() {
    val theme=OneConfigTheme.current;val settings=remember {TpAuraOptions.draft()}
    var expanded by remember {mutableStateOf(false)};var enabled by remember {mutableStateOf(AdminTpAura.enabled)}
    var revision by remember {mutableIntStateOf(0)};var status by remember {mutableStateOf("")}
    @Suppress("UNUSED_VARIABLE")val observed=revision
    val form=AdminOptionForm(settings){revision++;status="Unsaved changes"}
    LaunchedEffect(Unit){while(true){enabled=AdminTpAura.enabled;delay(100)}}
    Column(Modifier.fillMaxWidth().background(theme.componentBackground,ppShape(8.dp)).border(1.dp,theme.borderColor,ppShape(8.dp)).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            SocialText("TpAura",fontSize=17.sp,color=theme.textColor)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Chip(if(enabled)"Enabled" else "Disabled",selected=enabled){if(AdminFeatures.enabled()){AdminTpAura.setEnabled(!enabled);enabled=AdminTpAura.enabled}}
                Chip("Settings",selected=expanded){expanded=!expanded}
            }
        }
        SocialText("Route to a target, attack, then return or stay.",color=theme.textColorSecondary,fontSize=12.sp)
        AdminBindControls("TpAura")
        if(expanded) {
            form.number("Range","combat.range",6.0,100.0);form.choice("After attack","combat.afterAttack",listOf("Return","Stay"))
            if(settings.combat.afterAttack=="Return")form.number("Hold (ticks)","combat.hold",1.0,40.0)
            form.number("Field of view","combat.target.fov",0.0,180.0);form.number("Maximum hurt time","combat.target.hurtTime",0.0,10.0)
            form.multi("Target priorities","combat.target.priorities",TargetSelectorOptions.PRIORITIES,true)
            form.title("Clicker")
            form.choice("Technique","clicker.technique",listOf("Human","Constant"))
            for(end in listOf("Min","Max"))form.number("CPS $end","clicker.cps$end",1.0,30.0)
            form.number("Max clicks per tick","clicker.maxPerTick",1.0,5.0)
            form.number("Minimum cooldown min","clicker.minimumCooldownMin",0.0,2.0);form.number("Minimum cooldown max","clicker.minimumCooldownMax",0.0,2.0)
            form.toggle("Miss cooldown","clicker.missCooldown")
            form.title("Rotations");PrivateRotationsForm(form,settings.rotations)
            if(settings.rotations.mode=="AI")Chip("Reload models",selected=false){AdminTpAura.reloadModels()}
            form.title("Steps")
            form.number("Length","combat.steps.length",1.0,9.5);form.choice("Pacing","combat.steps.pacing",listOf("Batches","Burst","Instant"))
            if(settings.combat.steps.pacing=="Batches")form.number("Packets per tick","combat.steps.perTick",1.0,5.0)
            form.toggle("Render","render.enabled")
            if(settings.render.enabled) {
                form.toggle("Can be covered","render.canBeCovered");form.toggle("Ghost","render.ghost");form.number("Fade out (ms)","render.fadeOut",0.0,3000.0)
                for((label,key)in listOf("Route" to "route","Search" to "search","Destination" to "destination","Break" to "breakColor","Place" to "place","Target" to "target","Invalid" to "invalid"))form.text("$label color (#AARRGGBB)","render.$key",9)
            }
            Chip("Save settings",selected=false){status=runCatching {if(TpAuraOptions.save(settings))"Saved" else "Admin confirmation required"}.getOrElse {"Check ranges and colors"}}
            if(status.isNotEmpty())SocialText(status,color=theme.textColorSecondary,fontSize=12.sp)
        }
    }
}
