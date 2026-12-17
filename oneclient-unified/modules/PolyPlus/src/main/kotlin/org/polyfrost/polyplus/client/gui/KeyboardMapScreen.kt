@file:OptIn(org.polyfrost.oneconfig.api.ui.v1.ExperimentalOneConfigUiApi::class)
package org.polyfrost.polyplus.client.gui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.polyfrost.oneconfig.api.ui.v1.OneConfigUI
import org.polyfrost.oneconfig.api.ui.v1.keybind.KeybindManager
import org.polyfrost.oneconfig.api.ui.v1.keybind.OneConfigKeybind
import org.polyfrost.polyplus.client.admin.input.AdminBindings
import org.polyfrost.polyplus.client.gui.wardrobe.TitansButton

@Composable
internal fun KeyboardMapScreen() {
    var revision by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { while (true) { delay(500); revision++ } }
    val bindings = remember(revision) {
        (KeybindManager.configKeybinds().map { "${it.modTitle}: ${it.title}" to it.keybind } + AdminBindings.displayedBindings()).distinctBy { it.first }
    }
    val keys = remember(bindings) {
        bindings.flatMap { (label, bind) -> (bind.keyCodes ?: intArrayOf()).map { code -> OneConfigKeybind.keyName(code).uppercase(java.util.Locale.ROOT) to label } }.groupBy({ it.first }, { it.second })
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SocialText("Keyboard map", fontSize = 22.sp)
        SocialText("Highlighted keys have module bindings. Select a key to inspect its assignments; modifiers are shown below.", fontSize = 12.sp)
        val rows = listOf((1..12).map { "F$it" }, "1234567890".map(Char::toString), "QWERTYUIOP".map(Char::toString), "ASDFGHJKL".map(Char::toString), "ZXCVBNM".map(Char::toString), listOf("SPACE", "ENTER", "TAB", "SHIFT", "CTRL", "ALT"))
        for (row in rows) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            for (key in row) TitansButton(key, key in keys || selected == key) { selected = if (selected == key) null else key }
        }
        TitansButton("Edit keybinds") { OneConfigUI.open("oneconfig:keybinds") }
        val shown = if (selected == null) bindings else bindings.filter { (name, _) -> name in keys[selected].orEmpty() }
        if (shown.isEmpty()) SocialText("No module bindings on this key", fontSize = 12.sp)
        for ((name, binding) in shown) SocialText("$name · $binding", fontSize = 12.sp)
        SocialText("Mouse and unbound actions are included in the complete list. Vanilla controls remain in Minecraft's Controls menu.", fontSize = 11.sp)
    }
}
