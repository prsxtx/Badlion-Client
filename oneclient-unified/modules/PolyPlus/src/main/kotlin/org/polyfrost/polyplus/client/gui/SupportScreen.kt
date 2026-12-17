@file:OptIn(org.polyfrost.oneconfig.api.ui.v1.ExperimentalOneConfigUiApi::class)
package org.polyfrost.polyplus.client.gui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.JsonObject
import org.polyfrost.oneconfig.api.platform.v1.ModInfo
import org.polyfrost.oneconfig.api.platform.v1.Platform
import org.polyfrost.polyplus.client.gui.wardrobe.TitansButton
import org.polyfrost.polyplus.client.gui.wardrobe.WardrobeTextField
import org.polyfrost.polyplus.client.titans.TitansService

@Composable
internal fun SupportScreen() {
    var title by remember { mutableStateOf("") }
    var steps by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var issues by remember { mutableStateOf<List<String>>(emptyList()) }
    val version = remember {
        org.oneclient.unified.runtime.UnifiedPlatform.loader().getModContainer("oneclient_unified").orElse(null)
            ?.metadata?.getCustomValue("oneclient-unified")?.asObject?.get("buildVersion")?.asString
            ?: ModInfo.loadedMods.firstOrNull { it.id == "polyplus" }?.version ?: "unknown"
    }
    val minecraft = remember { Platform.compatibility().version() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SocialText("Support", fontSize = 22.sp)
        SocialText("Client: $version · Minecraft: $minecraft", fontSize = 12.sp)
        SocialText("Replay-System: Momentan noch in Arbeit.", fontSize = 12.sp)
        SocialText("Describe the problem and the exact steps to reproduce it. This form sends your text and version information to the client service when you press Send.", fontSize = 12.sp)
        WardrobeTextField(title, { title = it }, "Short title", Modifier.fillMaxWidth(), maxLength = 120)
        WardrobeTextField(steps, { steps = it }, "Steps to reproduce; expected and actual result", Modifier.fillMaxWidth().heightIn(min = 80.dp, max = 180.dp), maxLength = 4000, singleLine = false)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TitansButton(if (busy) "Working…" else "Send report") {
                if (!busy && title.isNotBlank() && steps.isNotBlank()) {
                    busy = true
                    val body = JsonObject().apply { addProperty("title", title); addProperty("steps", steps); addProperty("clientVersion", version); addProperty("minecraft", minecraft) }
                    TitansService.submit({ it.reportIssue(body) }) { result ->
                        busy = false
                        status = result.fold({ "Report ${it.get("id").asString} submitted" }, { "Report unavailable: ${it.message ?: "service error"}" })
                    }
                } else if (!busy) status = "Enter a title and reproduction steps"
            }
            TitansButton("My reports") {
                if (!busy) {
                    busy = true
                    TitansService.submit({ it.ownIssues() }) { result ->
                        busy = false
                        result.fold({ body ->
                            issues = body.getAsJsonArray("issues").map { item -> item.asJsonObject.let { "${it.get("status").asString} · ${it.get("title").asString}" } }
                            status = "${issues.size} recent reports"
                        }, { status = "Could not load reports: ${it.message ?: "service error"}" })
                    }
                }
            }
        }
        SocialText(status, fontSize = 12.sp)
        for (issue in issues) SocialText(issue, fontSize = 12.sp)
    }
}
