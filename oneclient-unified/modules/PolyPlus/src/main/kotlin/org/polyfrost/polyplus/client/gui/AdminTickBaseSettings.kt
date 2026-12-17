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
import org.polyfrost.polyplus.client.admin.AdminTickBase
import org.polyfrost.polyplus.client.admin.TickBaseOptions

@Composable internal fun TickBaseSettingsCard() {
    val theme=OneConfigTheme.current;val settings=remember {TickBaseOptions.draft()}
    var expanded by remember {mutableStateOf(false)}
    var enabled by remember {mutableStateOf(AdminTickBase.enabled)}
    var revision by remember {mutableIntStateOf(0)}
    var status by remember {mutableStateOf("")}
    @Suppress("UNUSED_VARIABLE") val observed=revision
    val form=AdminOptionForm(settings) {revision++;status="Unsaved changes"}
    LaunchedEffect(Unit){while(true){enabled=AdminTickBase.enabled;delay(100)}}
    Column(Modifier.fillMaxWidth().background(theme.componentBackground,ppShape(8.dp))
        .border(1.dp,theme.borderColor,ppShape(8.dp)).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            SocialText("TickBase",color=theme.textColor,fontSize=17.sp)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Chip(if(enabled)"Enabled" else "Disabled",selected=enabled) {
                    if(AdminFeatures.enabled()){AdminTickBase.setEnabled(!enabled);enabled=AdminTickBase.enabled}
                }
                Chip("Settings",selected=expanded){expanded=!expanded}
            }
        }
        SocialText("Save timer balance and spend it to reach a target earlier.",color=theme.textColorSecondary,fontSize=12.sp)
        AdminBindControls("TickBase")
        if(expanded) {
            form.choice("Mode","mode",listOf("Timer","HoldFirst","BurstFirst"))
            if(settings.mode=="Timer")form.number("Boost speed","boostSpeed",1.0,10.0) else {
                val group=if(settings.mode=="HoldFirst")"holdFirst" else "burstFirst"
                form.number("Max ticks","$group.maxTicks",1.0,20.0)
                form.number("Delay min (ticks)","$group.delayMin",0.0,20.0)
                form.number("Delay max (ticks)","$group.delayMax",0.0,20.0)
            }
            form.multi("Requirements","requires",listOf("KillAura","LookingAt","Click","OnGround"))
            if("KillAura" in settings.requires)SocialText("KillAura must be active to spend balance with this requirement.",color=theme.textColorSecondary,fontSize=12.sp)
            form.number("Chance (%)","chance",0.0,100.0)
            form.number("Cooldown min (ticks)","cooldownMin",0.0,100.0);form.number("Cooldown max (ticks)","cooldownMax",0.0,100.0)
            form.number("Attack cooldown","attackCooldown",0.0,1.0)
            form.number("Max balance (ticks)","maxBalance",0.0,40.0)
            form.number("Charge range","chargeRange",0.0,500.0);form.number("Charge speed","chargeSpeed",.1,1.0)
            form.toggle("Charge while using item","chargeWhileUsingItem");form.toggle("Reset balance on flag","resetBalanceOnFlag")
            form.toggle("Advantage","advantage.enabled")
            if(settings.advantage.enabled) {
                form.number("Enemy range","advantage.enemyRange",0.0,8.0)
                form.number("Knockback ticks","advantage.knockbackTicks",0.0,10.0)
                form.number("Knockback multiplier","advantage.knockbackMultiplier",0.0,3.0)
                form.toggle("Skip invulnerable","advantage.skipInvulnerable");form.toggle("Enemy cooldown","advantage.enemyCooldown")
                form.toggle("Criticals","advantage.criticals")
            }
            form.toggle("Visuals","visuals.enabled")
            if(settings.visuals.enabled) {
                form.text("Color (#AARRGGBB)","visuals.color",9);form.toggle("Balance ring","visuals.balanceRing")
            }
            Chip("Save settings",selected=false) {
                status=runCatching {if(TickBaseOptions.save(settings))"Saved" else "Admin confirmation required"}
                    .getOrElse {"Check ranges and colors"}
            }
            if(status.isNotEmpty())SocialText(status,color=theme.textColorSecondary,fontSize=12.sp)
        }
    }
}
