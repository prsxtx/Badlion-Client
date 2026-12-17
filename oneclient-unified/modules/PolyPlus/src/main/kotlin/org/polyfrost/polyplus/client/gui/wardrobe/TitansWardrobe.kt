@file:OptIn(org.polyfrost.oneconfig.api.ui.v1.ExperimentalOneConfigUiApi::class)

package org.polyfrost.polyplus.client.gui.wardrobe

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.Role
import com.google.gson.JsonNull
import kotlinx.coroutines.delay
import org.badlion.titans.cosmetics.CosmeticCatalog
import org.badlion.titans.cosmetics.LookLibrary
import org.badlion.titans.cosmetics.Selection
import org.polyfrost.oneconfig.api.ui.v1.theme.OneConfigTheme
import org.polyfrost.oneconfig.utils.v1.ClipboardHelper
import org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig as Options
import org.polyfrost.polyplus.client.gui.SocialText
import org.polyfrost.polyplus.client.gui.ppShape
import org.polyfrost.polyplus.client.gui.preview.PreviewRotation
import org.polyfrost.polyplus.client.gui.preview.PreviewTimeline
import org.polyfrost.polyplus.client.titans.TitansService
import org.polyfrost.polyplus.client.titans.TitansEmotes
import org.polyfrost.polyplus.client.titans.TitansSprays
import org.polyfrost.polyplus.client.utils.ClientPlatform
import org.polyfrost.polyplus.client.emotes.EmoteWheels
import java.util.UUID

private val LocalCosmeticAccount = staticCompositionLocalOf<UUID?> { null }
private val referenceKinds = listOf("cape", "hat", "shield", "wings", "spray", "sword", "bow", "companion")
private val equippedSlots = listOf(
    "hat" to "Hat",
    "companion" to "Companion",
    "secondPet" to "Second companion",
    "wings" to "Wings",
    "cape" to "Cape",
    "shield" to "Shield",
    "sword" to "Sword",
    "bow" to "Bow",
    "hologram" to "Hologram",
)

@Composable
internal fun TitansButton(label: String, selected: Boolean = false, onClick: () -> Unit) {
    val owner = LocalCosmeticAccount.current
    Box(Modifier.heightIn(min = 30.dp).clip(ppShape(6.dp))
        .background(if (selected) OneConfigTheme.accent else OneConfigTheme.current.chipBackground)
        .border(1.dp, OneConfigTheme.current.borderColor, ppShape(6.dp))
        .semantics { stateDescription = if (selected) "Selected" else "Not selected" }.clickable(role = Role.Button) {
            if (owner == null || owner == ClientPlatform.localPlayerUuid()) onClick()
        }
        .padding(horizontal = 10.dp, vertical = 7.dp), contentAlignment = Alignment.Center) {
        SocialText(label, color = if (selected) OneConfigTheme.current.accentTextColor else OneConfigTheme.current.textColor, fontSize = 12.sp)
    }
}

@Composable
private fun WardrobeCategory(label: String, selected: Boolean, onClick: () -> Unit) {
    val owner = LocalCosmeticAccount.current
    Box(
        Modifier.fillMaxWidth().height(29.dp).clip(ppShape(3.dp))
            .background(if (selected) Color(0xFF28C7E9) else Color.Transparent)
            .semantics { stateDescription = if (selected) "Selected" else "Not selected" }
            .clickable(role = Role.Button) {
                if (owner == null || owner == ClientPlatform.localPlayerUuid()) onClick()
            }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        SocialText(label, color = Color.White, fontSize = 12.sp)
    }
}

/** A provider in the existing wardrobe, using its live renderer, preview panel, fields and theme. */
@Composable
internal fun TitansWardrobe() {
    var owner by remember { mutableStateOf(ClientPlatform.localPlayerUuid()) }
    LaunchedEffect(Unit) {
        while (true) { owner = ClientPlatform.localPlayerUuid(); delay(100) }
    }
    key(owner) {
        CompositionLocalProvider(LocalCosmeticAccount provides owner) { TitansAccountWardrobe(owner) }
    }
}

@Composable
private fun TitansAccountWardrobe(owner: UUID) {
    var look by remember { mutableStateOf(TitansService.selection()) }
    var equipped by remember { mutableStateOf(look) }
    var category by remember { mutableStateOf("all") }
    var advanced by remember { mutableStateOf(false) }
    var kind by remember { mutableStateOf(Options.wardrobeCategory.takeIf { it in equippedSlots.map { slot -> slot.first } + listOf("emote", "effects", "spray", "equipped") } ?: "hat") }
    var query by remember { mutableStateOf(Options.wardrobeQuery.take(256)) }
    var favoritesOnly by remember { mutableStateOf(Options.wardrobeFavoritesOnly) }
    var sorting by remember { mutableIntStateOf(Options.wardrobeSort.coerceIn(0, 5)) }
    val sortLabels = listOf("Catalog", "Name A–Z", "Name Z–A", "Favorites first", "Available first", "New to this client")
    var seenAt by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    LaunchedEffect(kind, query, favoritesOnly, sorting) {
        delay(400)
        Options.wardrobeCategory = kind; Options.wardrobeQuery = query
        Options.wardrobeFavoritesOnly = favoritesOnly; Options.wardrobeSort = sorting
        Options.save()
    }
    var favorites by remember { mutableStateOf(Options.titansFavorites.toSet()) }
    var status by remember { mutableStateOf<String?>(null) }
    var connection by remember { mutableStateOf(TitansService.status) }
    var unlocked by remember { mutableStateOf(TitansService.unlocked) }
    var staffRevision by remember { mutableStateOf(org.badlion.titans.cosmetics.StaffCosmetics.revision()) }
    var staffAllowed by remember { mutableStateOf(org.polyfrost.polyplus.client.titans.TitansStaffCosmetics.allowed()) }
    var sharing by remember { mutableStateOf(Options.titansShareLook) }
    var outfitMode by remember { mutableStateOf(false) }
    var outfitName by remember { mutableStateOf("") }
    var outfitsText by remember { mutableStateOf(Options.titansOutfits) }
    var undoOutfits by remember { mutableStateOf<String?>(null) }
    var wheelSlot by remember { mutableStateOf<Int?>(null) }
    var hologram by remember { mutableStateOf(look.id("hologram").orEmpty()) }
    var linkedColors by remember { mutableStateOf(Options.titansLinkedPalette) }
    var quality by remember { mutableIntStateOf(Options.titansQuality) }
    var studio by remember { mutableStateOf(false) }
    var compactPreview by remember { mutableStateOf(false) }
    var equipFeedback by remember { mutableStateOf(TitansService.equipStatus) }
    var pinnedComparison by remember { mutableStateOf<Selection?>(null) }
    var comparing by remember { mutableStateOf(false) }
    var spray by remember { mutableStateOf(Options.titansSpray) }
    val library = remember(outfitsText) { runCatching { LookLibrary(outfitsText) }.getOrElse { LookLibrary() } }
    val rotation = remember { PreviewRotation(FRONT_YAW_DEG) }
    var playing by remember { mutableStateOf(true) }
    var timeline by remember { mutableStateOf("0.00 s") }
    DisposableEffect(Unit) {
        PreviewTimeline.begin()
        onDispose { TitansService.preview = null; TitansService.previewItemKind = null; TitansService.previewLeftHand = false; PreviewTimeline.end() }
    }
    LaunchedEffect(look.wardrobeId("emote")) { PreviewTimeline.clock.seek(0.0) }
    LaunchedEffect(look, unlocked, kind, studio) {
        if (studio) return@LaunchedEffect
        do {
            val seconds = PreviewTimeline.seconds()
            timeline = String.format(java.util.Locale.ROOT, "%.2f s", seconds)
            val preview = if (look.wardrobeId("emote") != null) look.withWardrobeNumber("emoteAge", ((seconds * 1000).toLong() % 6000).toInt()) else look
            TitansService.preview = preview.withoutLocked(unlocked)
            TitansService.previewItemKind = kind.takeIf { it == "sword" || it == "bow" }
            delay(33)
        } while (true)
    }
    LaunchedEffect(Unit) {
        while (true) {
            connection = TitansService.status; unlocked = TitansService.unlocked
            staffRevision = org.badlion.titans.cosmetics.StaffCosmetics.revision()
            staffAllowed = org.polyfrost.polyplus.client.titans.TitansStaffCosmetics.allowed()
            sharing = Options.titansShareLook
            equipped = TitansService.selection()
            equipFeedback = TitansService.equipStatus
            delay(500)
        }
    }
    LaunchedEffect(kind, staffRevision, staffAllowed) {
        val history = runCatching { com.google.gson.JsonParser.parseString(Options.wardrobeSeenAt).asJsonObject }.getOrElse { com.google.gson.JsonObject() }
        var changed = false
        val discoveredAt = System.currentTimeMillis()
        for (entry in CosmeticCatalog.entries(kind)) {
            if (org.badlion.titans.cosmetics.StaffCosmetics.privateId(entry.id()) && !staffAllowed) continue
            val key = "$kind:${entry.id()}"
            if (!history.has(key) && history.size() < 10000) { history.addProperty(key, discoveredAt); changed = true }
        }
        seenAt = history.entrySet().mapNotNull { (key, value) -> runCatching { key to value.asLong }.getOrNull() }.toMap()
        if (changed) { Options.wardrobeSeenAt = history.toString(); Options.save() }
    }
    val entries = remember(kind, query, favoritesOnly, favorites, staffRevision, staffAllowed, sorting, unlocked, seenAt) {
        CosmeticCatalog.entries(kind).filter { (kind != "hat" || it.model() != null) &&
            (!org.badlion.titans.cosmetics.StaffCosmetics.privateId(it.id()) || staffAllowed) &&
            (query.isBlank() || it.label().contains(query, true) || it.id().contains(query, true)) &&
            (!favoritesOnly || "$kind:${it.id()}" in favorites) }.let { filtered ->
                when (sorting) {
                    1 -> filtered.sortedBy { it.label().lowercase(java.util.Locale.ROOT) }
                    2 -> filtered.sortedByDescending { it.label().lowercase(java.util.Locale.ROOT) }
                    3 -> filtered.sortedByDescending { "$kind:${it.id()}" in favorites }
                    4 -> filtered.sortedBy { CosmeticCatalog.seasonalTheme(it.id())?.let(unlocked::contains) == false }
                    5 -> filtered.sortedByDescending { seenAt["$kind:${it.id()}"] ?: 0L }
                    else -> filtered
                }
            }
    }
    fun saveLibrary() {
        if (owner != ClientPlatform.localPlayerUuid()) return
        undoOutfits = outfitsText; outfitsText = library.toString(); Options.titansOutfits = outfitsText; Options.save()
    }
    fun selectedId(): String? = cosmeticId(look, kind)
    fun unequip(slot: String, activeId: String) {
        ClientPlatform.runOnMain {
            if (owner == ClientPlatform.localPlayerUuid() && TitansService.unequip(owner, slot, activeId)) {
                if (cosmeticId(look, slot) == activeId) {
                    look = when (slot) {
                        "hologram" -> look.withHologram(null)
                        "secondPet" -> look.withPremiumOption(slot, JsonNull.INSTANCE)
                        else -> look.withId(slot, null)
                    }
                    if (slot == "hologram") hologram = ""
                }
                status = "Cosmetic unequipped"
            }
            equipped = TitansService.selection()
        }
    }

    if (!advanced) {
        val catalog = remember(staffRevision, staffAllowed) {
            referenceKinds.flatMap(CosmeticCatalog::entries).filter { entry ->
                (entry.kind() != "hat" || entry.model() != null) &&
                    (staffAllowed || !org.badlion.titans.cosmetics.StaffCosmetics.privateId(entry.id()))
            }
        }
        val visible = remember(catalog, category, query) {
            catalog.filter { entry ->
                val matchesCategory = when (category) {
                    "all" -> true
                    "premium" -> CosmeticCatalog.seasonalTheme(entry.id()) != null
                    "weapons" -> entry.kind() == "sword" || entry.kind() == "bow"
                    "boots", "icon", "bandana" -> entry.kind() == "hat" && entry.id().contains(category, true)
                    else -> entry.kind() == category
                }
                matchesCategory && (query.isBlank() || entry.label().contains(query, true) || entry.id().contains(query, true))
            }
        }
        fun isAvailable(entry: CosmeticCatalog.Entry) =
            CosmeticCatalog.seasonalTheme(entry.id())?.let(unlocked::contains) != false

        fun isEquipped(entry: CosmeticCatalog.Entry) =
            (if (entry.kind() == "spray") spray else cosmeticId(equipped, entry.kind())) == entry.id()

        fun showPreview(entry: CosmeticCatalog.Entry) {
            if (!isAvailable(entry) || owner != ClientPlatform.localPlayerUuid()) return
            kind = entry.kind()
            status = null
            if (kind != "spray") look = equipped.withId(kind, entry.id())
            rotation.yaw = if (kind == "cape" || kind == "wings") BACK_YAW_DEG else FRONT_YAW_DEG
        }

        ReferenceWardrobe(category, visible, ::isEquipped, ::isAvailable, query, { query = it }, { selected ->
            category = selected
            status = null
            look = equipped
            if (selected == "aura") {
                kind = "effects"
                advanced = true
            }
        }, rotation, status, { advanced = true }, ::showPreview) { entry ->
            ClientPlatform.runOnMain {
                if (owner == ClientPlatform.localPlayerUuid() && isAvailable(entry)) {
                    val slot = entry.kind()
                    val id = entry.id()
                    val selected = isEquipped(entry)
                    showPreview(entry)
                    when {
                        slot == "spray" -> {
                            spray = if (selected) "" else id
                            Options.titansSpray = spray
                            Options.save()
                        }
                        selected -> unequip(slot, id)
                        else -> {
                            TitansService.select(slot, id)
                            equipped = TitansService.selection()
                            look = equipped
                        }
                    }
                }
            }
        }
        return
    }

    if (comparing && pinnedComparison != null) {
        CosmeticComparison(pinnedComparison!!.withoutLocked(unlocked), look.withoutLocked(unlocked),
            choose = { look = it; comparing = false }, back = { comparing = false })
        return
    }
    if (studio) {
        TitansPhotoStudio(look.withoutLocked(unlocked)) { studio = false; playing = PreviewTimeline.clock.playing() }
        return
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
    // The parent also scales its design surface to fit the window. Its logical
    // width can stay large in a small window, so include the rendered width.
    val windowSize = LocalWindowInfo.current.containerSize
    val compact = maxWidth < 700.dp || windowSize.width < 1100 || windowSize.height < 620
    Row(Modifier.fillMaxSize().padding(horizontal = if (compact) 8.dp else 25.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        if (!compact || !compactPreview) {
        Column(
            Modifier.width(if (compact) 112.dp else 151.dp).fillMaxHeight()
                .clip(ppShape(3.dp)).background(Color(0x9511161B))
                .verticalScroll(rememberScrollState()).padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            WardrobeCategory("Your Cosmetics", false) { look = equipped; advanced = false }
            WardrobeCategory("Equipped", !outfitMode && kind == "equipped") { kind = "equipped"; outfitMode = false }
            WardrobeCategory("Capes", !outfitMode && kind == "cape") { kind = "cape"; outfitMode = false; rotation.yaw = BACK_YAW_DEG }
            WardrobeCategory("Hats", !outfitMode && kind == "hat") { kind = "hat"; outfitMode = false }
            WardrobeCategory("Wings", !outfitMode && kind == "wings") { kind = "wings"; outfitMode = false; rotation.yaw = BACK_YAW_DEG }
            WardrobeCategory("Emotes", !outfitMode && kind == "emote") { kind = "emote"; outfitMode = false; rotation.yaw = FRONT_YAW_DEG }
            WardrobeCategory("Sprays", !outfitMode && kind == "spray") { kind = "spray"; outfitMode = false; query = "" }
            WardrobeCategory("Shields", !outfitMode && kind == "shield") { kind = "shield"; outfitMode = false; rotation.yaw = FRONT_YAW_DEG }
            WardrobeCategory("Weapons", !outfitMode && kind == "sword") { kind = "sword"; outfitMode = false; rotation.yaw = FRONT_YAW_DEG }
            WardrobeCategory("Bows", !outfitMode && kind == "bow") { kind = "bow"; outfitMode = false }
            WardrobeCategory("Companions", !outfitMode && kind == "companion") { kind = "companion"; outfitMode = false }
            WardrobeCategory("Hologram", !outfitMode && kind == "hologram") { kind = "hologram"; outfitMode = false; hologram = look.id("hologram").orEmpty() }
            WardrobeCategory("Effects", !outfitMode && kind == "effects") { kind = "effects"; outfitMode = false }
            WardrobeCategory("Outfits", outfitMode) { outfitMode = !outfitMode }
        }
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (compact) TitansButton("Show preview & equip") { compactPreview = true }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                TitansButton("Favorites", favoritesOnly) { favoritesOnly = !favoritesOnly }
                TitansButton("Sort: ${sortLabels[sorting]}") { sorting = (sorting + 1) % sortLabels.size }
                TitansButton(if (sharing) "Look sharing: on" else "Look sharing: off", sharing) { Options.titansShareLook = !sharing; sharing = !sharing; Options.save() }
                TitansButton("Quality: ${listOf("Auto", "High", "Low").getOrElse(quality) { "Auto" }}") { quality = (quality + 1) % 3; Options.titansQuality = quality; Options.save() }
                TitansButton("Photo Studio") { studio = true }
                TitansButton("Pin comparison A") { pinnedComparison = look }
                if (pinnedComparison != null) TitansButton("Compare A / B") { comparing = true }
            }
            SocialText(connection, color = OneConfigTheme.current.textColorSecondary, fontSize = 11.sp)
            if (equipFeedback.isNotEmpty()) SocialText(equipFeedback, fontSize = 11.sp)
            if (outfitMode) {
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    WardrobeTextField(outfitName, { outfitName = it }, "Outfit name", Modifier.weight(1f), maxLength = 32)
                    TitansButton("Save look") {
                        status = runCatching { library.save(outfitName, look); saveLibrary(); "Outfit saved locally" }.getOrElse { it.message }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    TitansButton("Copy look") { status = if (ClipboardHelper.setString(LookLibrary.exportLook(look))) "Look copied" else "Clipboard unavailable" }
                    TitansButton("Import look") { status = runCatching { look = LookLibrary.importLook(ClipboardHelper.getString()); "Imported into preview · press Equip to apply" }.getOrElse { "Invalid look: ${it.message}" } }
                    if (undoOutfits != null) TitansButton("Undo") {
                        outfitsText = undoOutfits!!; Options.titansOutfits = outfitsText; Options.save(); undoOutfits = null
                    }
                }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(library.outfits(), key = { it.id() }) { outfit ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { TitansButton(outfit.name()) { look = outfit.look(); status = "Outfit preview · press Equip to apply" } }
                            TitansButton("Remove") { library.remove(outfit.id()); saveLibrary() }
                        }
                    }
                }
            } else if (kind == "equipped") {
                val current = equippedSlots.mapNotNull { (slot, label) ->
                    cosmeticId(equipped, slot)?.let { Triple(slot, label, it) }
                }
                if (current.isEmpty()) {
                    SocialText("No cosmetics equipped", color = OneConfigTheme.current.textColorSecondary, fontSize = 12.sp)
                }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    items(current, key = { it.first }) { (slot, label, id) ->
                        val catalogKind = if (slot == "secondPet") "companion" else slot
                        val name = if (slot == "hologram") null else CosmeticCatalog.get(catalogKind, id)?.label()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            SocialText(name?.let { "$label · $it" } ?: label, modifier = Modifier.weight(1f), fontSize = 12.sp)
                            TitansButton("Unequip") { unequip(slot, id) }
                        }
                    }
                }
            } else if (kind == "hologram") {
                SocialText("Maximum 32 visible characters", color = OneConfigTheme.current.textColorSecondary, fontSize = 12.sp)
                WardrobeTextField(hologram, { value ->
                    hologram = value
                    status = runCatching { look = look.withHologram(value); "Message preview · press Equip to apply" }.getOrElse { it.message }
                }, "Message / &#RRGGBB / <gradient:#ff0000:#00ff00>text</gradient>", Modifier.fillMaxWidth(), maxLength = 1024)
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    TitansButton("Clear message") { hologram = ""; look = look.withHologram(null) }
                    TitansButton("Gold") { hologram = "&6Badlion Client"; look = look.withHologram(hologram) }
                    TitansButton("Gradient") { hologram = "<gradient:#2baed4:#ffd369>Badlion Client</gradient>"; look = look.withHologram(hologram) }
                }
                Spacer(Modifier.weight(1f))
            } else if (kind == "effects") {
                TitansEffectControls(look) { look = it }
            } else if (kind == "spray") {
                WardrobeTextField(query, { query = it }, "Search sprays", Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    TitansButton("Preview on block") {
                        ClientPlatform.runOnMain {
                            if (!TitansSprays.begin(spray)) status = "Join a world to preview this spray"
                        }
                    }
                    SocialText("K opens the spray wheel in game", fontSize = 11.sp)
                }
                TitansCosmeticGrid(kind, entries, spray, favorites, unlocked, Modifier.weight(1f),
                    onSelect = { entry, locked -> if (!locked && owner == ClientPlatform.localPlayerUuid()) { spray = entry.id(); Options.titansSpray = spray; Options.save() } },
                    onFavorite = { key ->
                        if (owner != ClientPlatform.localPlayerUuid()) return@TitansCosmeticGrid
                        favorites = if (key in favorites) favorites - key else (favorites + key).take(1024).toSet()
                        Options.titansFavorites = favorites.toTypedArray(); Options.save()
                    })
            } else {
                WardrobeTextField(query, { query = it }, "Search cosmetics", Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    TitansButton("None", selectedId() == null) { look = look.withId(kind, null) }
                    TitansButton("Random") {
                        val allowed = entries.filter { CosmeticCatalog.seasonalTheme(it.id())?.let(unlocked::contains) != false }
                        allowed.randomOrNull()?.let { look = look.withId(kind, it.id()) }
                    }
                    TitansButton("Reset preview") { look = TitansService.selection() }
                }
                if (kind != "emote") {
                    val slot = kind
                    cosmeticId(equipped, slot)?.let { activeId ->
                        TitansButton("Unequip ${CosmeticCatalog.get(slot, activeId)?.label() ?: slot}") {
                            unequip(slot, activeId)
                        }
                    }
                }
                TitansCosmeticGrid(
                    kind, entries, selectedId(), favorites, unlocked, Modifier.weight(1f),
                    onSelect = { entry, locked ->
                        if (locked) status = "The service has not released this New Year collection yet"
                        else { look = look.withId(kind, entry.id()); status = null }
                    },
                    onFavorite = { key ->
                        if (owner != ClientPlatform.localPlayerUuid()) return@TitansCosmeticGrid
                        favorites = if (key in favorites) favorites - key else (favorites + key).take(1024).toSet()
                        Options.titansFavorites = favorites.toTypedArray()
                        Options.save()
                    },
                )
            }
        }
        }
        if (!compact || compactPreview) {
        Column((if (compact) Modifier.weight(1f) else Modifier.width(290.dp)).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (compact) TitansButton("Back to selection") { compactPreview = false }
            PreviewPanel(null, status, Modifier.fillMaxWidth().weight(1f), heading = "Badlion Client" to "Local preview", rotation = rotation,
                headCosmetic = CosmeticCatalog.get("hat", look.wardrobeId("hat"))?.anchor() == "head",
                onResetRotation = { rotation.userRotated = false; rotation.yaw = FRONT_YAW_DEG; rotation.pitch = 0f })
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                TitansButton(if (playing) "Pause" else "Resume") {
                    if (playing) PreviewTimeline.clock.pause() else PreviewTimeline.clock.resume()
                    playing = PreviewTimeline.clock.playing()
                }
                TitansButton("−50 ms") { PreviewTimeline.clock.step(-.05); playing = false }
                TitansButton("+50 ms") { PreviewTimeline.clock.step(.05); playing = false }
                TitansButton("Reset") { PreviewTimeline.clock.seek(0.0) }
                SocialText(timeline, color = OneConfigTheme.current.textColorSecondary, fontSize = 10.sp)
            }
            Column(Modifier.fillMaxWidth().heightIn(max = 210.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                val wardrobeColor = when (kind) { "hat" -> "hatColor"; "wings" -> "wingsColor"; "sword", "bow" -> "itemColor"; else -> null }
                val styleColor = when (kind) { "cape" -> "capeColor"; "shield" -> "shieldColor"; "companion" -> "petColor"; else -> null }
                if (wardrobeColor != null || styleColor != null) {
                    val color = wardrobeColor?.let(look::wardrobeNumber) ?: look.styleNumber(styleColor!!, 0xFFFFFF)
                    TitansColorField("Color", color) { value ->
                        look = if (linkedColors) look.withLinkedColor(value) else wardrobeColor?.let { look.withWardrobeNumber(it, value) } ?: look.withStyleNumber(styleColor!!, value)
                    }
                    TitansButton(if (linkedColors) "Linked palette: on" else "Linked palette: off", linkedColors) {
                        linkedColors = !linkedColors; Options.titansLinkedPalette = linkedColors; Options.save()
                        if (linkedColors) look = look.withLinkedColor(color)
                    }
                }
                if (kind == "hologram") {
                    val appearance = look.json().get("premium").takeUnless { it.isJsonNull }?.asJsonObject
                    TitansColorField("Primary", appearance?.get("primary")?.asInt ?: 0xFFD369) { look = look.withPremiumOption("primary", com.google.gson.JsonPrimitive(it)) }
                    TitansColorField("Secondary", appearance?.get("secondary")?.asInt ?: 0x76D7FF) { look = look.withPremiumOption("secondary", com.google.gson.JsonPrimitive(it)) }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        for (effect in listOf("none", "gradient", "rainbow", "pulse")) TitansButton(effect, appearance?.get("hologramEffect")?.asString == effect) {
                            look = look.withPremiumOption("hologramEffect", com.google.gson.JsonPrimitive(effect))
                        }
                    }
                }
                //? if > 1.8.9 {
                if (kind == "sword" || kind == "bow") {
                    var left by remember { mutableStateOf(TitansService.previewLeftHand) }
                    TitansButton(if (left) "Preview: left hand" else "Preview: right hand") { left = !left; TitansService.previewLeftHand = left }
                }
                //?}
                if (kind in setOf("hat", "companion", "wings", "cape", "shield", "sword", "bow") && selectedId() != null) {
                    TitansStepper("Size (%)", look.size(kind), Selection.minSize(kind), 150, if (kind == "shield") 1 else 5) { look = look.withSize(kind, it) }
                    TitansButton("Reset size") { look = look.withSize(kind, Selection.defaultSize(kind)) }
                    if (kind == "hat") {
                        for (axis in listOf("x", "y", "z")) {
                            TitansStepper("Position ${axis.uppercase()} (px)", look.hatPosition(axis), -16, 16, 1) {
                                look = look.withHatPosition(axis, it)
                            }
                        }
                        TitansButton("Reset position") { look = look.resetHatPosition() }
                    }
                }
                if (kind == "companion") {
                    TitansButton(if (look.leftShoulder()) "Left shoulder" else "Right shoulder") { look = look.withLeftShoulder(!look.leftShoulder()) }
                    TitansStepper("Side offset", look.styleNumber("petOffset", 0), 0, 30, 2) { look = look.withStyleNumber("petOffset", it) }
                    TitansStepper("Height", look.styleNumber("petHeight", 0), -20, 20, 2) { look = look.withStyleNumber("petHeight", it) }
                    TitansButton(if (look.petAnimations()) "Animations: on" else "Animations: off", look.petAnimations()) { look = look.withPetAnimations(!look.petAnimations()) }
                }
                if (kind == "wings") {
                    TitansStepper("Speed", look.number("wingsSpeed"), 25, 200, 5) { look = look.withNumber("wingsSpeed", it) }
                }
                if (kind == "cape") {
                    var cloth by remember { mutableStateOf(Options.titansClothCapes) }
                    TitansButton(if (cloth) "Cloth simulation: on" else "Cloth simulation: off", cloth) { cloth = !cloth; Options.titansClothCapes = cloth; Options.save() }
                    var fps by remember { mutableIntStateOf(Options.titansCapeFps) }
                    TitansStepper("Animation FPS", fps, 1, 60, 1) { fps = it; Options.titansCapeFps = it; Options.save() }
                }
                if (kind == "emote") {
                    look.wardrobeId("emote")?.let { selected ->
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            TitansButton("Play") {
                                org.polyfrost.polyplus.client.utils.ClientPlatform.runOnMain {
                                    status = if (TitansEmotes.play(selected)) "Emote started" else "Join a world to play the emote"
                                }
                            }
                            TitansButton("Add to wheel") {
                                val entry = TitansEmotes.wheelId(selected)
                                if (entry != null) {
                                    val slot = wheelSlot
                                    val placed = if (slot == null) EmoteWheels.addToFirstEmpty(EmoteWheels.activeIndex, entry) else { EmoteWheels.assign(EmoteWheels.activeIndex, slot, entry); slot }
                                    status = if (placed == null) "Wheel is full · select a slot to replace" else "Added to wheel ${EmoteWheels.activeIndex + 1}"
                                    wheelSlot = null
                                }
                            }
                        }
                    }
                    TitansButton("Stop emote") { org.polyfrost.polyplus.client.utils.ClientPlatform.runOnMain { TitansEmotes.stop() } }
                    EmoteWheelEditor(wheelSlot, { null }, { wheelSlot = it }, Modifier.fillMaxWidth().height(290.dp))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TitansButton("Equip", true) {
                    TitansService.equip(look)
                    equipped = TitansService.selection()
                    look = equipped
                    equipFeedback = TitansService.equipStatus
                    status = equipFeedback
                }
                TitansButton("Clear all") { look = Selection.empty() }
            }
        }
        }
    }
    }
}

private fun cosmeticId(look: Selection, kind: String): String? = when (kind) {
    "cape", "shield", "wings", "hologram" -> look.id(kind)
    "secondPet" -> look.json().get("premium")?.takeIf { it.isJsonObject }?.asJsonObject
        ?.get(kind)?.takeIf { it.isJsonPrimitive }?.asString
    else -> look.wardrobeId(kind)
}

@Composable
private fun TitansEffectControls(look: Selection, onChange: (Selection) -> Unit) {
    val appearance = remember(look) { org.badlion.titans.cosmetics.PremiumLook.of(look, 1) }
    val options = remember {
        listOf(
            Triple("Trail", "trail", listOf("none", "stars", "blossoms", "embers")),
            Triple("Footprints", "footprints", listOf("none", "snow", "light", "paws")),
            Triple("Aura", "aura", listOf("none", "runes", "orbit", "halo")),
            Triple("Welcome effect", "welcome", listOf("none", "stars", "ripple", "embers")),
            Triple("Shield effect", "shieldFx", listOf("none", "gears", "flames", "runes")),
            Triple("Material", "material", listOf("matte", "metal", "crystal", "glow")),
            Triple("Charm", "charm", listOf("none", "star", "crystal", "lantern", "comet")),
            Triple("Shoulder edition", "edition", listOf("none", "royal", "eclipse", "verdant", "astral")),
            Triple("Pet trick", "petTrick", listOf("none", "wave", "spin", "bounce", "sleep")),
        )
    }
    val selected = remember(look) { look.json().get("premium").takeUnless { it.isJsonNull }?.asJsonObject }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        TitansColorField("Primary", appearance?.primary() ?: 0xFFD369) { onChange(look.withPremiumOption("primary", com.google.gson.JsonPrimitive(it))) }
        TitansColorField("Secondary", appearance?.secondary() ?: 0x76D7FF) { onChange(look.withPremiumOption("secondary", com.google.gson.JsonPrimitive(it))) }
        for ((label, key, values) in options) {
            SocialText(label, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                val current = selected?.get(key)?.asString ?: values.first()
                for (value in values) TitansButton(value.replaceFirstChar(Char::titlecase), value == current) {
                    var updated = look.withPremiumOption(key, com.google.gson.JsonPrimitive(value))
                    if (key == "petTrick") updated = updated.withPremiumOption("trickNonce", com.google.gson.JsonPrimitive(System.currentTimeMillis()))
                        .withPremiumOption("trickAge", com.google.gson.JsonPrimitive(if (value == "none") 6000 else 0))
                    onChange(updated)
                }
            }
        }
        var petName by remember(appearance?.petName()) { mutableStateOf(appearance?.petName().orEmpty()) }
        WardrobeTextField(petName, { draft ->
            petName = draft
            runCatching { look.withPremiumOption("petName", com.google.gson.JsonPrimitive(draft)) }.onSuccess(onChange)
        }, "Companion name", Modifier.fillMaxWidth(), maxLength = 16)
        SocialText("Second companion", fontSize = 12.sp)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            TitansButton("None", appearance?.secondPet() == null) { onChange(look.withPremiumOption("secondPet", com.google.gson.JsonNull.INSTANCE)) }
            for (pet in CosmeticCatalog.entries("companion")) {
                val available = CosmeticCatalog.seasonalTheme(pet.id())?.let(TitansService.unlocked::contains) != false
                if (available) TitansButton(pet.label(), appearance?.secondPet() == pet.id()) {
                    onChange(look.withPremiumOption("secondPet", com.google.gson.JsonPrimitive(pet.id())))
                }
            }
        }
    }
}

@Composable
private fun TitansColorField(label: String, color: Int, onChange: (Int) -> Unit) {
    var draft by remember(color) { mutableStateOf(String.format(java.util.Locale.ROOT, "%06X", color)) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(16.dp).clip(ppShape(3.dp)).background(androidx.compose.ui.graphics.Color(0xFF000000.toInt() or color)))
        SocialText(label, color = OneConfigTheme.current.textColor, fontSize = 11.sp)
        WardrobeTextField(draft, { value ->
            if (value.all { it in "0123456789abcdefABCDEF#" }) {
                draft = value
                val hex = value.removePrefix("#")
                if (hex.length == 6) hex.toIntOrNull(16)?.let(onChange)
            }
        }, "RRGGBB", Modifier.weight(1f), maxLength = 7)
        TitansButton("White") { onChange(0xFFFFFF) }
    }
}

@Composable
private fun TitansStepper(label: String, value: Int, min: Int, max: Int, step: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        SocialText("$label: $value", color = OneConfigTheme.current.textColor, fontSize = 12.sp, modifier = Modifier.weight(1f))
        TitansButton("−") { onChange((value - step).coerceIn(min, max)) }
        TitansButton("+") { onChange((value + step).coerceIn(min, max)) }
    }
}

