@file:OptIn(org.polyfrost.oneconfig.api.ui.v1.ExperimentalOneConfigUiApi::class)

package org.polyfrost.polyplus.client.gui.wardrobe

import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Collections
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.logging.log4j.LogManager
import org.badlion.titans.cosmetics.CosmeticCatalog
import org.badlion.titans.geometry.CosmeticThumbnails
import org.polyfrost.compose.backend.asComposeImageBitmap
import org.polyfrost.compose.render.PolyBitmap
import org.polyfrost.oneconfig.api.ui.v1.theme.OneConfigTheme
import org.polyfrost.polyplus.client.gui.SocialText
import org.polyfrost.polyplus.client.gui.ppShape
import org.polyfrost.polyplus.client.utils.ClientPlatform

/** Retain only a small number of account/category positions during this client session. */
internal object CosmeticScrollPositions {
    private val states = object : LinkedHashMap<String, LazyListState>(32, .75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, LazyListState>): Boolean = size > 64
    }
    fun state(key: String): LazyListState = states.getOrPut(key) { LazyListState() }
}

private object TitansPreviewImages {
    private val logger = LogManager.getLogger()
    private val decoder = Dispatchers.Default.limitedParallelism(2)
    private val images = Collections.synchronizedMap(object : LinkedHashMap<String, ImageBitmap>(32, .75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, ImageBitmap>): Boolean = size > 160
    })

    fun cached(key: String): ImageBitmap? = if (key.contains(":staff/")) null else images[key]

    suspend fun get(kind: String, id: String): ImageBitmap? {
        if (org.badlion.titans.cosmetics.StaffCosmetics.privateId(id)) {
            if (!org.polyfrost.polyplus.client.titans.TitansStaffCosmetics.allowed()) return null
            org.polyfrost.polyplus.client.titans.TitansStaffCosmetics.request(kind, id, true)
            val png = org.badlion.titans.cosmetics.StaffCosmetics.preview(kind, id) ?: return null
            return withContext(decoder) { PolyBitmap.decode(png)?.asComposeImageBitmap() }
        }
        val key = "$kind:$id"
        return withContext(decoder) {
            images[key] ?: runCatching {
                CosmeticThumbnails.png(kind, id)?.let { PolyBitmap.decode(it)?.asComposeImageBitmap() }
            }.onFailure { logger.warn("Could not render cosmetic preview {}", key, it) }
                .getOrNull()?.also { images[key] = it }
        }
    }
}

@Composable
internal fun TitansSprayTile(entry: CosmeticCatalog.Entry, selected: Boolean, unlocked: Set<String>, onSelect: () -> Unit) {
    val locked = CosmeticCatalog.seasonalTheme(entry.id())?.let(unlocked::contains) == false
    val art by produceState(TitansPreviewImages.cached("spray:${entry.id()}"), entry.id()) {
        value = TitansPreviewImages.get("spray", entry.id())
    }
    val shape = ppShape(7.dp)
    Column(Modifier.fillMaxSize().clip(shape).background(OneConfigTheme.current.chipBackground)
        .border(1.dp, if (selected) OneConfigTheme.accent else OneConfigTheme.current.borderColor, shape)
        .clickable(enabled = !locked, onClick = onSelect).padding(5.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        art?.let { Image(it, null, Modifier.weight(1f).fillMaxWidth(), contentScale = ContentScale.Fit) }
        SocialText(if (locked) "Locked" else entry.label(), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun TitansCosmeticGrid(
    kind: String,
    entries: List<CosmeticCatalog.Entry>,
    selectedId: String?,
    favorites: Set<String>,
    unlocked: Set<String>,
    modifier: Modifier,
    onSelect: (CosmeticCatalog.Entry, Boolean) -> Unit,
    onFavorite: (String) -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // Keep a dedicated gutter so the draggable scrollbar never covers a cosmetic card.
        val columns = ((maxWidth - 16.dp).value / 142f).toInt().coerceIn(1, 4)
        val rows = remember(entries, columns) { entries.chunked(columns) }
        val account = ClientPlatform.localPlayerUuid()
        val listState = remember(account, kind) { CosmeticScrollPositions.state("$account:$kind") }
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(rows, key = { "$kind:${it.first().id()}" }) { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { entry ->
                            val key = "$kind:${entry.id()}"
                            val locked = CosmeticCatalog.seasonalTheme(entry.id())?.let(unlocked::contains) == false
                            TitansCosmeticCard(
                                kind, entry, entry.id() == selectedId, key in favorites, locked,
                                Modifier.weight(1f),
                                onSelect = { onSelect(entry, locked) },
                                onFavorite = { onFavorite(key) },
                            )
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            Box(Modifier.width(8.dp).fillMaxHeight()) {
                if (listState.canScrollBackward || listState.canScrollForward) {
                    VerticalScrollbar(
                        adapter = rememberScrollbarAdapter(listState),
                        modifier = Modifier.fillMaxSize()
                            .background(OneConfigTheme.current.borderColor.copy(alpha = .35f), ppShape(4.dp))
                            .semantics { contentDescription = "Scroll cosmetics" },
                        style = LocalScrollbarStyle.current.copy(minimalHeight = 32.dp, thickness = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun rememberWardrobeThumbnail(kind: String, id: String): ImageBitmap? {
    val key = "$kind:$id"
    val image by produceState(TitansPreviewImages.cached(key), key) {
        do {
            value = TitansPreviewImages.cached(key) ?: TitansPreviewImages.get(kind, id)
            if (value == null && org.badlion.titans.cosmetics.StaffCosmetics.privateId(id)) kotlinx.coroutines.delay(300)
            else break
        } while (org.polyfrost.polyplus.client.titans.TitansStaffCosmetics.allowed())
    }
    return image?.takeIf {
        !org.badlion.titans.cosmetics.StaffCosmetics.privateId(id) ||
            org.polyfrost.polyplus.client.titans.TitansStaffCosmetics.allowed()
    }
}

@Composable
private fun TitansCosmeticCard(
    kind: String,
    entry: CosmeticCatalog.Entry,
    selected: Boolean,
    favorite: Boolean,
    locked: Boolean,
    modifier: Modifier,
    onSelect: () -> Unit,
    onFavorite: () -> Unit,
) {
    val key = "$kind:${entry.id()}"
    val art = rememberWardrobeThumbnail(kind, entry.id())
    val animated = remember(key) { CosmeticThumbnails.animated(kind, entry.id()) }
    val shape = ppShape(10.dp)
    Box(
        modifier.height(157.dp)
            .clip(shape)
            .background(OneConfigTheme.current.chipBackground)
            .border(if (selected) 2.dp else 1.dp,
                if (selected) OneConfigTheme.accent else OneConfigTheme.current.borderColor, shape)
            .clickable(role = Role.Button, onClick = onSelect)
            .semantics { stateDescription = if (locked) "Locked · preview available" else if (selected) "Selected in preview" else "Available" }
            .padding(8.dp),
    ) {
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                Modifier.fillMaxWidth().weight(1f).clip(ppShape(5.dp))
                    .background(Color.Black.copy(alpha = .22f)),
                contentAlignment = Alignment.Center,
            ) {
                art?.let {
                    Image(it, contentDescription = null, contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(6.dp))
                }
            }
            SocialText(entry.label(), fontSize = 12.sp, color = OneConfigTheme.current.textColor,
                fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 2,
                overflow = TextOverflow.Ellipsis)
            if (locked) SocialText("Locked", fontSize = 10.sp, color = OneConfigTheme.current.textColorSecondary)
            else if (selected) SocialText("✓ Previewing", fontSize = 10.sp, color = OneConfigTheme.current.textColor)
        }
        val favoriteLabel = if (favorite) "Remove from favorites" else "Add to favorites"
        Box(
            Modifier.align(Alignment.TopStart).size(23.dp).clip(ppShape(5.dp))
                .background(Color.Black.copy(alpha = .8f))
                .clickable(role = Role.Button, onClick = onFavorite)
                .semantics { contentDescription = favoriteLabel },
            contentAlignment = Alignment.Center,
        ) {
            SocialText(if (favorite) "★" else "☆", fontSize = 13.sp,
                color = if (favorite) OneConfigTheme.accent else OneConfigTheme.current.textColor)
        }
        if (animated) {
            Box(
                Modifier.align(Alignment.TopEnd).size(23.dp).clip(ppShape(5.dp))
                    .background(Color.Black.copy(alpha = .44f))
                    .semantics { contentDescription = "Animated cosmetic" },
                contentAlignment = Alignment.Center,
            ) {
                SocialText("▶", fontSize = 10.sp, color = OneConfigTheme.current.textColor)
            }
        }
    }
}
