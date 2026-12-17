package org.polyfrost.polyplus.client.gui.wardrobe

import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.badlion.titans.cosmetics.CosmeticCatalog
import org.polyfrost.compose.backend.asComposeImageBitmap
import org.polyfrost.compose.render.PolyBitmap
import org.polyfrost.oneconfig.api.ui.v1.keybind.trackTextInputFocus
import org.polyfrost.oneconfig.internal.ui.LocalCloseRequest
import org.polyfrost.polyplus.client.gui.REFERENCE_ART
import org.polyfrost.polyplus.client.gui.ReferenceMenuFont
import org.polyfrost.polyplus.client.gui.SocialText
import org.polyfrost.polyplus.client.gui.ppShape
import org.polyfrost.polyplus.client.gui.preview.PlayerPreview
import org.polyfrost.polyplus.client.gui.preview.PreviewRotation
import org.polyfrost.polyplus.client.utils.ClientPlatform

private val accent = Color(0xFF28C7E9)
private val outline = Color(0xFF3B4448)
private val surface = Color(0xE51A1E20)
private val frame = RoundedCornerShape(2.dp)
private val categoryIcons = mapOf(
    "cape" to "cloak", "hat" to "hat", "boots" to "boots", "bandana" to "bandana",
    "shield" to "shield", "wings" to "wings", "spray" to "spray", "weapons" to "weapon",
    "companion" to "companion", "aura" to "aura", "icon" to "icons", "options" to "cog_wheel",
)
private object WardrobeArt {
    val logo by lazy { load(REFERENCE_ART + "connection-logo.png") }
    val close by lazy { load(REFERENCE_ART + "wardrobe/close.png") }
    val icons by lazy { categoryIcons.mapValues { (_, name) -> load(REFERENCE_ART + "wardrobe/$name.png") } }

    private fun load(path: String): ImageBitmap? =
        WardrobeArt::class.java.getResourceAsStream("/$path")?.use {
            runCatching { PolyBitmap.decode(it.readBytes())?.asComposeImageBitmap() }.getOrNull()
        }
}

internal val wardrobeCategories = listOf(
    "all" to "All Cosmetics",
    "premium" to "Premium",
    "cape" to "Cloaks",
    "hat" to "Accessories",
    "boots" to "Boots",
    "bandana" to "Bandanas",
    "shield" to "Shields",
    "wings" to "Wings",
    "spray" to "Sprays",
    "weapons" to "Weapons",
    "companion" to "Companions",
    "aura" to "Auras",
    "icon" to "Icons",
)

@Composable
internal fun ReferenceWardrobe(
    category: String,
    entries: List<CosmeticCatalog.Entry>,
    equipped: (CosmeticCatalog.Entry) -> Boolean,
    available: (CosmeticCatalog.Entry) -> Boolean,
    query: String,
    changeQuery: (String) -> Unit,
    changeCategory: (String) -> Unit,
    rotation: PreviewRotation,
    status: String?,
    openOptions: () -> Unit,
    preview: (CosmeticCatalog.Entry) -> Unit,
    toggle: (CosmeticCatalog.Entry) -> Unit,
) {
    val close = LocalCloseRequest.current
    Column(Modifier.fillMaxSize().padding(8.dp).border(.5.dp, outline, frame).clip(frame)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(30.dp).background(Color(0xE4111415))) {
            val searchWidth = (maxWidth * .23f).coerceIn(120.dp, 290.dp)
            WardrobeArt.logo?.let {
                Image(it, "Badlion Client", Modifier.align(Alignment.CenterStart)
                    .padding(start = 4.dp).width(100.dp).height(23.dp))
            }
            Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                WardrobeTab("Store", Modifier.width(100.dp)) {
                    ClientPlatform.openUri("https://store.badlion.net/")
                }
                WardrobeTab("Your Cosmetics", Modifier.width(100.dp), selected = true) { changeCategory("all") }
            }
            Row(Modifier.align(Alignment.CenterEnd).padding(end = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(
                    query, { if (it.length <= 256) changeQuery(it) },
                    Modifier.width(searchWidth).height(17.dp).border(.5.dp, outline, frame)
                        .padding(horizontal = 4.dp).trackTextInputFocus(),
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 10.sp, fontFamily = ReferenceMenuFont),
                    cursorBrush = SolidColor(Color.White),
                    decorationBox = { inner ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) SocialText("Search...", color = Color(0xFF919698), fontSize = 10.sp)
                            inner()
                        }
                    },
                )
                WardrobeTab("×", Modifier.width(18.dp).semantics { contentDescription = "Close cosmetics" },
                    icon = WardrobeArt.close, iconOnly = true, onClick = close)
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize().padding(top = 8.dp, bottom = 8.dp, start = 4.dp, end = 8.dp)) {
            val previewWidth = maxWidth * .297f
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                Column(
                    Modifier.width(82.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    wardrobeCategories.forEach { (id, label) ->
                        WardrobeTab(label, Modifier.width(70.dp), category == id, sidebar = true,
                            icon = WardrobeArt.icons[id], indent = id == "premium") { changeCategory(id) }
                    }
                    WardrobeTab("Options", Modifier.width(70.dp), sidebar = true,
                        icon = WardrobeArt.icons["options"], onClick = openOptions)
                }
                WardrobeCatalog(category, entries, equipped, available, preview, toggle, Modifier.weight(1f).fillMaxHeight())
                Box(Modifier.width(previewWidth).fillMaxHeight().clip(frame).background(surface).border(.5.dp, outline, frame)) {
                    PlayerPreview(Modifier.fillMaxSize(), autoSpin = false, rotation = rotation, live = true, modelScale = .29f)
                    status?.let {
                        SocialText(it, color = Color.White, fontSize = 10.sp, textAlign = TextAlign.Center,
                            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(7.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun WardrobeTab(
    label: String,
    modifier: Modifier,
    selected: Boolean = false,
    sidebar: Boolean = false,
    icon: ImageBitmap? = null,
    indent: Boolean = false,
    iconOnly: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier.height(if (sidebar) 18.dp else 17.dp).clip(frame)
            .background(if (selected) accent else Color.Transparent)
            .then(if (sidebar) Modifier else Modifier.border(.5.dp, outline, frame))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp),
        contentAlignment = if (sidebar) Alignment.CenterStart else Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (icon != null) Image(icon, null, Modifier.size(if (iconOnly) 9.dp else 10.dp))
            if (indent) Spacer(Modifier.width(10.dp))
            if (!iconOnly || icon == null) SocialText(label, color = Color.White, fontSize = 9.sp, maxLines = 1)
        }
    }
}

@Composable
private fun WardrobeCatalog(
    category: String,
    entries: List<CosmeticCatalog.Entry>,
    equipped: (CosmeticCatalog.Entry) -> Boolean,
    available: (CosmeticCatalog.Entry) -> Boolean,
    preview: (CosmeticCatalog.Entry) -> Unit,
    toggle: (CosmeticCatalog.Entry) -> Unit,
    modifier: Modifier,
) {
    BoxWithConstraints(modifier) {
        val columns = (maxWidth.value / 150f).toInt().coerceIn(1, 3)
        val cardInset = (maxWidth * .063f).coerceAtMost(48.dp)
        val rows = remember(entries, columns) { entries.chunked(columns) }
        val account = ClientPlatform.localPlayerUuid()
        val scroll = remember(account, category) { CosmeticScrollPositions.state("$account:reference:$category") }
        LazyColumn(Modifier.fillMaxSize().padding(end = 9.dp), state = scroll, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(rows, key = { "${it.first().kind()}:${it.first().id()}" }) { row ->
                Row(Modifier.fillMaxWidth().padding(horizontal = cardInset)) {
                    row.forEach { entry ->
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            WardrobeCard(entry, equipped(entry), available(entry), { preview(entry) }, { toggle(entry) })
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        if (entries.isEmpty()) {
            SocialText("No matching cosmetics", color = Color(0xFFD2D7D9), fontSize = 10.sp,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp))
        }
        val track = Modifier.align(Alignment.CenterEnd).width(4.dp).fillMaxHeight().border(.5.dp, outline, frame)
        if (scroll.canScrollForward || scroll.canScrollBackward) {
            VerticalScrollbar(rememberScrollbarAdapter(scroll), track.semantics { contentDescription = "Scroll cosmetics" },
                style = LocalScrollbarStyle.current.copy(
                    minimalHeight = 24.dp, thickness = 4.dp, shape = frame,
                    unhoverColor = accent, hoverColor = accent,
                ))
        } else {
            Box(track)
        }
    }
}

@Composable
private fun WardrobeCard(
    entry: CosmeticCatalog.Entry,
    selected: Boolean,
    enabled: Boolean,
    preview: () -> Unit,
    toggle: () -> Unit,
) {
    val thumbnail = rememberWardrobeThumbnail(entry.kind(), entry.id())
    Column(
        Modifier.widthIn(max = 123.dp).fillMaxWidth().height(123.dp).clip(frame).background(surface)
            .border(.5.dp, outline, frame).clickable(onClick = preview).padding(vertical = 9.dp, horizontal = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        SocialText(entry.label(), color = Color.White, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.weight(1f).width(64.dp), contentAlignment = Alignment.Center) {
            thumbnail?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) }
        }
        val tint = when {
            selected -> Color(0xFF72E65D)
            enabled -> Color(0xFF42484A)
            else -> Color(0xFF2C3031)
        }
        Box(
            Modifier.size(30.dp, 15.dp).clip(ppShape(8.dp)).background(tint)
                .semantics { contentDescription = entry.label() }
                .toggleable(value = selected, enabled = enabled, role = Role.Switch, onValueChange = { toggle() })
                .padding(2.dp),
            contentAlignment = if (selected) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(Modifier.size(11.dp).background(Color.White, ppShape(8.dp)), contentAlignment = Alignment.Center) {
                SocialText(if (selected) "✓" else "×", color = tint, fontSize = 8.sp)
            }
        }
    }
}
