@file:OptIn(org.polyfrost.oneconfig.api.ui.v1.ExperimentalOneConfigUiApi::class)

package org.polyfrost.crosshair.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.polyfrost.compose.backend.asComposeImageBitmap
import org.polyfrost.compose.render.PolyBitmap
import org.polyfrost.crosshair.config.CrosshairDesign
import org.polyfrost.crosshair.config.CrosshairProfile
import org.polyfrost.crosshair.config.CrosshairPixels
import org.polyfrost.crosshair.config.CrosshairCircles
import org.polyfrost.crosshair.config.GridSize
import org.polyfrost.crosshair.config.ModConfig
import org.polyfrost.oneconfig.api.config.v1.Property
import org.polyfrost.oneconfig.api.config.v1.Visualizer
import org.polyfrost.oneconfig.api.ui.v1.components.Chip
import org.polyfrost.oneconfig.api.ui.v1.components.Text
import org.polyfrost.oneconfig.api.ui.v1.theme.OneConfigTheme
import java.util.function.Predicate

@Composable
fun CrosshairCustomizer(profile: CrosshairProfile, prop: Property<*>) {
    var tab by remember(profile) { mutableIntStateOf(profile.designMode.get() ?: 2) }
    val savePreset = {
        val image = profile.image.get().orEmpty()
        val circles = profile.circles.get().orEmpty()
        val entry = image + if (circles.isEmpty()) "" else "|$circles"
        ModConfig.setFavorites((ModConfig.favoriteList() + entry).distinct())
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
            listOf("Custom", "Preset", "Canvas").forEachIndexed { index, label ->
                val selected = tab == index
                val edge = Color(0x66ffffff)
                Box(
                    Modifier.weight(1f).height(28.dp)
                        .background(if (selected) Color(0xff12bfe9) else Color(0x80212121))
                        .border(1.dp, edge)
                        .clickable {
                            tab = index
                            profile.designMode.set(index)
                            if (index == 0) profile.applyDesign()
                            ModConfig.save()
                        },
                    contentAlignment = Alignment.Center,
                ) { Text(label, Modifier, Color.White, 13.sp) }
            }
        }
        when (tab) {
            0 -> BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (maxWidth < 350.dp) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Preview(profile, Modifier.fillMaxWidth().height(180.dp), savePreset)
                    Controls(profile)
                } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Preview(profile, Modifier.weight(1f).aspectRatio(1.24f), savePreset)
                    Box(Modifier.weight(1f)) { Controls(profile) }
                }
            }
            1 -> {
                Preview(profile, Modifier.fillMaxWidth().height(200.dp), savePreset)
                CrosshairDesign.TYPES.toList().chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { label ->
                            Chip(label, selected = profile.designType.watch() == CrosshairDesign.TYPES.indexOf(label), onClick = {
                                profile.designType.set(CrosshairDesign.TYPES.indexOf(label))
                                profile.applyDesign()
                                ModConfig.save()
                            })
                        }
                    }
                }
                val favorites = remember(ModConfig.favorites.watch()) { ModConfig.favoriteList() }
                favorites.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { entry ->
                            Favorite(entry, onLoad = {
                                val parts = entry.split("|", limit = 2)
                                CrosshairPixels.fromBase64(parts[0])?.let { pixels ->
                                    val grid = GridSize.fitting(pixels.size)
                                    profile.designMode.set(2)
                                    profile.gridSize.set(grid.ordinal)
                                    profile.write(pixels.resized(grid.cells, false), CrosshairCircles.load(parts.getOrElse(1) { "" }, grid.cells, false))
                                    ModConfig.save()
                                }
                            }, onRemove = { ModConfig.setFavorites(ModConfig.favoriteList() - entry) })
                        }
                    }
                }
            }
            else -> CrosshairEditor(profile, prop)
        }
    }
}

@Composable
private fun Controls(profile: CrosshairProfile) {
    var advanced by remember(profile) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        profile.designControls.forEach { Control(it) }
        Chip("Advanced", selected = advanced, onClick = { advanced = !advanced })
        if (advanced) {
            profile.advancedDesignControls.forEach { Control(it) }
            listOfNotNull(
                profile.rotation, profile.customScaleEnabled, profile.customScale, profile.smoothScale,
                profile.showInThirdPerson, profile.visibleInDebug, profile.visibleInSpectator, profile.bowEnabled,
                profile.bowScale, ModConfig.highlightHostile, ModConfig.highlightPassive, ModConfig.highlightPlayers,
            ).forEach { Control(it) }
        }
    }
}

@Composable
private fun Control(property: Property<*>) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(property.title?.toString().orEmpty(), Modifier.weight(1f), color = OneConfigTheme.current.textColorSecondary, fontSize = 12.sp)
        Box(Modifier.weight(1.25f), contentAlignment = Alignment.CenterEnd) {
            val visualizer = property.getMetadata<Visualizer>("visualizer")
                ?: if (property.get() is Boolean) Visualizer.SwitchVisualizer() else null
            visualizer?.visualize(property)
        }
    }
}

@Composable
private fun Preview(profile: CrosshairProfile, modifier: Modifier, savePreset: () -> Unit) {
    val source = profile.image.watch().orEmpty()
    val pixels = remember(source) { profile.pixels() }
    val outline = profile.outlineEnabled.watch() == true
    val thickness = profile.outlineThickness.watch() ?: .5f
    val border = profile.outlineColor.watch()?.argb ?: -0x1000000
    val dotOutline = profile.designDotOutline.watch() == true
    val mode = profile.designMode.watch()
    val rotation = profile.rotation.watch() ?: 0f
    val mask = remember(source, outline, thickness, dotOutline, mode) {
        val shape = if (mode != 2 && !dotOutline)
            profile.designPixels(includeDot = false).resized(pixels.size, profile.resizeStretch.get() == true) else pixels
        if (outline) shape.outline(thickness, 1) else null
    }
    val image = remember {
        runCatching {
            CrosshairProfile::class.java.getResourceAsStream("/assets/polyplus/onboarding/motion-test.png")
                ?.use { PolyBitmap.decode(it.readBytes())?.asComposeImageBitmap() }
        }.getOrNull()
    }
    val theme = OneConfigTheme.current
    Box(modifier.background(theme.borderColor).border(1.dp, theme.borderColor)) {
        if (image != null) Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Canvas(Modifier.fillMaxSize()) {
            val scale = 2f
            val origin = Offset((size.width - pixels.size * scale) / 2f, (size.height - pixels.size * scale) / 2f)
            fun layer(data: IntArray, override: Int? = null) {
                for (i in data.indices) {
                    if (data[i] ushr 24 == 0) continue
                    drawRect(Color(override ?: data[i]), origin + Offset(i % pixels.size * scale, i / pixels.size * scale), Size(scale, scale))
                }
            }
            rotate(rotation) {
                mask?.let { layer(it.argb, border) }
                layer(pixels.argb)
            }
        }
        Box(
            Modifier.align(Alignment.TopStart).padding(5.dp)
                .background(Color(0xcc202020)).border(1.dp, Color(0x80ffffff))
                .clickable(onClick = savePreset).padding(horizontal = 6.dp, vertical = 3.dp),
        ) {
            Text("Save preset", Modifier, Color.White, 11.sp)
        }
    }
}

@Composable
private fun <T> Property<T>.watch(): T? {
    var value by remember(this) { mutableStateOf(get()) }
    DisposableEffect(this) {
        val listener = Predicate<T> { value = it; false }
        addCallback(listener)
        onDispose { removeCallback(listener) }
    }
    return value
}
