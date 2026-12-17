@file:OptIn(org.polyfrost.oneconfig.api.ui.v1.ExperimentalOneConfigUiApi::class)

package org.polyfrost.polyplus.client.gui.wardrobe

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.badlion.titans.cosmetics.CosmeticCatalog
import org.polyfrost.oneconfig.api.ui.v1.theme.ProvideOneConfigTheme
import org.polyfrost.oneconfig.internal.ui.compose.ComposeScreen
import org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig as Options
import org.polyfrost.polyplus.client.gui.SocialText
import org.polyfrost.polyplus.client.titans.TitansService
import org.polyfrost.polyplus.client.titans.TitansSprays
import org.polyfrost.polyplus.client.utils.ClientPlatform
import kotlin.math.cos
import kotlin.math.sin

internal class TitansSprayWheel : ComposeScreen(RenderMode.CONTINUOUS) {
    @Composable override fun compose() = ProvideOneConfigTheme {
        val pages = remember { CosmeticCatalog.entries("spray").chunked(8) }
        var page by remember { mutableIntStateOf(pages.indexOfFirst { group -> group.any { it.id() == Options.titansSpray } }.coerceAtLeast(0)) }
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val radius = minOf(155f, maxWidth.value * .37f, maxHeight.value * .33f)
            pages.getOrNull(page).orEmpty().forEachIndexed { index, entry ->
                val angle = index * Math.PI / 4 - Math.PI / 2
                Box(Modifier.offset((cos(angle) * radius).dp, (sin(angle) * radius).dp)
                    .width((radius * .72f).dp).height((radius * .54f).dp)) {
                    TitansSprayTile(entry, entry.id() == Options.titansSpray, TitansService.unlocked) {
                        ClientPlatform.runOnMain { TitansSprays.begin(entry.id()) }
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SocialText("Sprays", fontSize = 15.sp)
                if (pages.size > 1) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    TitansButton("‹") { page = (page + pages.size - 1) % pages.size }
                    SocialText("${page + 1} / ${pages.size}", fontSize = 12.sp)
                    TitansButton("›") { page = (page + 1) % pages.size }
                }
                TitansButton("Close") { ClientPlatform.runOnMain { ClientPlatform.setScreen(null) } }
            }
        }
    }
}
