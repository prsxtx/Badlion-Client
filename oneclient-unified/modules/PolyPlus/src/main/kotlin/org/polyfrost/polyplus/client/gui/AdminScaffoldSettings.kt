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
import org.polyfrost.polyplus.client.admin.AdminScaffold
import org.polyfrost.polyplus.client.admin.ScaffoldOptions
import org.polyfrost.polyplus.client.admin.scaffold.ScaffoldFields

@Composable internal fun ScaffoldSettingsCard() {
    val theme=OneConfigTheme.current;val settings=remember {ScaffoldOptions.draft()}
    var expanded by remember {mutableStateOf(false)};var enabled by remember {mutableStateOf(AdminScaffold.enabled)}
    var revision by remember {mutableIntStateOf(0)};var status by remember {mutableStateOf("")}
    var group by remember {mutableStateOf("General")}
    @Suppress("UNUSED_VARIABLE")val observed=revision
    val form=AdminOptionForm(settings){revision++;status="Unsaved changes"}
    LaunchedEffect(Unit){while(true){enabled=AdminScaffold.enabled;delay(100)}}
    Column(Modifier.fillMaxWidth().background(theme.componentBackground,ppShape(8.dp)).border(1.dp,theme.borderColor,ppShape(8.dp)).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            SocialText("Scaffold",fontSize=17.sp,color=theme.textColor)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Chip(if(enabled)"Enabled" else "Disabled",selected=enabled){if(AdminFeatures.enabled()){AdminScaffold.setEnabled(!enabled);enabled=AdminScaffold.enabled}}
                Chip("Settings",selected=expanded){expanded=!expanded}
            }
        }
        SocialText("Place blocks beneath the player with configurable bridging and tower techniques.",color=theme.textColorSecondary,fontSize=12.sp)
        AdminBindControls("Scaffold")
        if(expanded) {
            val groups=remember {ScaffoldFields.fields.map {it.group}.distinct()}
            groups.chunked(3).forEach {row->Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){row.forEach {name->Chip(name,selected=group==name){group=name}}}}
            for(field in ScaffoldFields.fields.filter {it.group==group})when(field.kind) {
                "toggle"->form.toggle(field.label,field.property)
                "number"->form.number(field.label,field.property,field.low,field.high)
                "choice"->form.choice(field.label,field.property,field.choices)
                "multi"->form.multi(field.label,field.property,field.choices,field.property=="godModes")
                "text"->form.text(field.label,field.property,if(field.property.endsWith("Color")||field.property=="color")9 else 8192)
            }
            if(group=="Rotations")PrivateRotationsForm(form,settings.rotations,combat=false)
            Chip("Save settings",selected=false){status=runCatching {if(ScaffoldOptions.save(settings))"Saved" else "Admin confirmation required"}.getOrElse {"Check ranges, selections and block IDs"}}
            if(status.isNotEmpty())SocialText(status,color=theme.textColorSecondary,fontSize=12.sp)
        }
    }
}
