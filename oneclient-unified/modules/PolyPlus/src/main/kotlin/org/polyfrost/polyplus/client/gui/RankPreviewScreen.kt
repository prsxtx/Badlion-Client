@file:OptIn(org.polyfrost.oneconfig.api.ui.v1.ExperimentalOneConfigUiApi::class)
package org.polyfrost.polyplus.client.gui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.badlion.titans.Rank
import org.polyfrost.compose.backend.asComposeImageBitmap
import org.polyfrost.compose.render.PolyBitmap
import org.polyfrost.polyplus.client.gui.wardrobe.WardrobeTextField

@Composable
internal fun RankPreviewScreen() {
    var name by remember { mutableStateOf("Player") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SocialText("Rank preview", fontSize = 22.sp)
        SocialText("Preview the published rank icons and colors with a sample name.", fontSize = 12.sp)
        WardrobeTextField(name, { name = it }, "Sample player name", Modifier.fillMaxWidth(), maxLength = 16)
        for (rank in Rank.values()) {
            val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, rank) {
                value = withContext(Dispatchers.IO) {
                    Rank::class.java.getResourceAsStream("/assets/adin/textures/ranks/${rank.id()}_nametag.png")?.use { PolyBitmap.decode(it.readBytes())?.asComposeImageBitmap() }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                bitmap?.let { Image(it, rank.label() + " icon", Modifier.size(24.dp)) }
                SocialText("${rank.label()} · $name", color = Color(0xFF000000.toInt() or rank.color()), fontSize = 15.sp)
            }
        }
    }
}
