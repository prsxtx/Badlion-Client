package org.polyfrost.polyplus.client.gui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import org.polyfrost.oneconfig.internal.ui.compose.ComposeScreen
import org.polyfrost.oneconfig.internal.ui.themes.Theme
import org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig
import org.polyfrost.polyplus.client.PolyPlusMainMenuConfig
import org.polyfrost.polyplus.client.utils.ClientPlatform

//? if > 1.8.9 {
import net.minecraft.client.gui.components.AbstractButton
import net.minecraft.client.gui.screens.PauseScreen
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen
import net.minecraft.network.chat.contents.TranslatableContents
//?} else {
/*import net.minecraft.client.gui.screen.menu.GameMenuScreen as PauseScreen
import net.minecraft.client.gui.screen.menu.multiplayer.MultiplayerScreen as JoinMultiplayerScreen
import net.minecraft.client.gui.widget.ButtonWidget
import org.polyfrost.polyplus.mixin.client.access.ScreenAccessor
*///?}

//? if >= 26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor
//?} elif > 1.8.9 {
/*import net.minecraft.client.gui.GuiGraphics
*///?}

//? if >= 1.21.9 {
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.input.KeyEvent
//?}

class PolyPlusPauseScreen(private val vanilla: PauseScreen) : ComposeScreen(RenderMode.CONTINUOUS) {
    private var actions by mutableStateOf(emptyList<PauseAction>())

    override fun init() {
        super.init()
        syncVanilla()
    }

    private fun syncVanilla() {
        //? if >= 1.21.11 {
        vanilla.init(width, height)
        //?} else {
        /*vanilla.init(Minecraft.getInstance(), width, height)
        *///?}
        //? if > 1.8.9 {
        actions = vanilla.children().filterIsInstance<AbstractButton>()
            .filter { it.visible && !PauseMenuPanel.isEssentialWidget(it) }
            .map { button ->
                PauseAction((button.message.contents as? TranslatableContents)?.key.orEmpty(),
                    button.message.string, button.isActive) {
                    ClientPlatform.runOnMain {
                        if (button.isActive) {
                            //? if >= 1.21.9 {
                            button.onPress(KeyEvent(InputConstants.KEY_RETURN, 0, 0))
                            //?} else {
                            /*button.onPress()
                            *///?}
                        }
                    }
                }
            }
        //?} else {
        /*val access = vanilla as ScreenAccessor
        actions = access.`polyplus$buttons`().filter { it.visible }.map { button ->
            val key = when (button.id) {
                4 -> "menu.returnToGame"
                0 -> "menu.options"
                1 -> "menu.disconnect"
                else -> ""
            }
            PauseAction(key, button.message, button.active) {
                ClientPlatform.runOnMain { if (button.active) access.`polyplus$buttonClicked`(button) }
            }
        }
        *///?}
    }

    private fun syncSize() {
        if (vanilla.width != width || vanilla.height != height) syncVanilla()
    }

    //? if >= 26.1 {
    override fun extractBackground(ctx: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, tickDelta: Float) {
        syncSize()
        super.extractBackground(ctx, mouseX, mouseY, tickDelta)
        extractMenuBackground(ctx)
    }
    //?} elif > 1.8.9 {
    /*override fun renderBackground(ctx: GuiGraphics, mouseX: Int, mouseY: Int, tickDelta: Float) {
        syncSize()
        super.renderBackground(ctx, mouseX, mouseY, tickDelta)
        renderMenuBackground(ctx)
    }
    *///?} else {
    /*override fun render(mouseX: Int, mouseY: Int, tickDelta: Float) {
        syncSize()
        renderBackground()
        super.render(mouseX, mouseY, tickDelta)
    }
    *///?}

    //? if > 1.8.9 {
    override fun blurAlpha(): Float =
        (Minecraft.getInstance().options.menuBackgroundBlurriness / 5f).coerceIn(0f, 1f)

    override fun isPauseScreen(): Boolean = vanilla.isPauseScreen

    override fun onClose() {
        resume()
    }
    //?} else {
    /*override fun shouldPauseGame(): Boolean = true
    *///?}

    private fun resume() = ClientPlatform.runOnMain {
        if (ClientPlatform.currentScreen() === this) ClientPlatform.setScreen(null)
    }

    private fun openServers() = ClientPlatform.runOnMain { ClientPlatform.setScreen(JoinMultiplayerScreen(this)) }

    private fun reloadResources() = ClientPlatform.runOnMain {
        //? if > 1.8.9 {
        Minecraft.getInstance().reloadResourcePacks()
        //?} else {
        /*Minecraft.getInstance().reloadResources()
        *///?}
    }

    @Composable
    override fun compose() {
        Theme {
            ReferencePauseMenu(
                width, actions, ::resume, ::openServers, ::reloadResources,
            )
        }
    }

    companion object {
        @JvmStatic
        fun replace(screen: Screen?): Screen? =
            if (PolyPlusMainMenuConfig.usePolyPlusPauseMenu && screen is PauseScreen && showsMenu(screen)) {
                PolyPlusPauseScreen(screen)
            } else screen

        private fun showsMenu(screen: PauseScreen): Boolean =
            //? if > 1.8.9 {
            screen.showsPauseMenu()
            //?} else {
            /*true
            *///?}
    }
}

private data class PauseAction(val key: String, val label: String, val enabled: Boolean, val press: () -> Unit)
private val menuKeys = setOf("menu.returnToGame", "menu.options", "menu.disconnect", "menu.returnToMenu")
private const val STORE = "https://store.badlion.net/"
private val premiumRibbon = GenericShape { size, _ ->
    val inset = size.height * .55f
    moveTo(0f, 0f)
    lineTo(size.width, 0f)
    lineTo(size.width - inset, size.height)
    lineTo(inset, size.height)
    close()
}

@Composable
private fun ReferencePauseMenu(
    guiWidth: Int,
    actions: List<PauseAction>,
    resume: () -> Unit,
    servers: () -> Unit,
    reload: () -> Unit,
) {
    var extras by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val scale = maxWidth.value / (guiWidth.coerceAtLeast(1) * 2f)
        if (!scale.isFinite() || scale <= 0f) return@BoxWithConstraints
        CompositionLocalProvider(LocalDensity provides scaledDensity(scale)) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val columnWidth = (maxWidth - 24.dp).coerceIn(180.dp, 420.dp)
                val top = if (maxHeight < 460.dp) 54.dp else maxHeight * .117f
                val available = (maxHeight - top - 54.dp).coerceAtLeast(80.dp)
                val premium = { ClientPlatform.openUri(STORE) }
                val options = actions.firstOrNull { it.key == "menu.options" }
                val quit = actions.firstOrNull { it.key == "menu.disconnect" || it.key == "menu.returnToMenu" }

                Row(
                    Modifier.align(Alignment.TopCenter).width((maxWidth * .32f).coerceIn(312.dp, 800.dp))
                        .height(50.dp).background(Color(0xE6262626), premiumRibbon)
                        .border(1.dp, Color(0xff16c2ed), premiumRibbon),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
                ) {
                    SocialText("PREMIUM+", color = Color(0xffffca45), fontSize = 21.sp, fontFamily = ReferenceMenuFont)
                    Spacer(Modifier.width(20.dp))
                    ReferencePauseButton("UPGRADE", Modifier.width(150.dp).height(34.dp), accent = true, press = premium)
                }
                ReferencePauseButton(if (extras) "×" else "☰", Modifier.align(Alignment.TopStart).padding(10.dp).size(38.dp)) { extras = !extras }
                Column(
                    Modifier.align(Alignment.TopCenter).offset(y = top).width(columnWidth)
                        .heightIn(max = available).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RasterImage(REFERENCE_ART + "connection-logo.png", Modifier.width(312.dp).height(76.dp))
                    Spacer(Modifier.height(1.dp))
                    if (extras) {
                        ReferencePauseButton("Back", Modifier.fillMaxWidth()) { extras = false }
                        actions.filter { it.key !in menuKeys }.forEach { action ->
                            ReferencePauseButton(action.label, Modifier.fillMaxWidth(), action.enabled, press = action.press)
                        }
                    } else {
                        ReferencePauseButton("Back to Game", Modifier.fillMaxWidth(), press = actions.firstOrNull { it.key == "menu.returnToGame" }?.press ?: resume)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ReferencePauseButton("Emotes", Modifier.weight(1f)) {
                                PolyPlusCosmeticsConfig.wardrobeCategory = "emote"
                                PolyPlusOneConfigIntegration.openCosmetics()
                            }
                            ReferencePauseButton("Cosmetics", Modifier.weight(1f), press = PolyPlusOneConfigIntegration::openCosmetics)
                        }
                        ReferencePauseButton("Mods", Modifier.fillMaxWidth(), press = PolyPlusOneConfigIntegration::openMods)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ReferencePauseButton("Server List", Modifier.weight(1f), press = servers)
                            ReferencePauseButton("Premium", Modifier.weight(1f), press = premium)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ReferencePauseButton("MC Options", Modifier.weight(1f), options?.enabled == true) { options?.press?.invoke() }
                            ReferencePauseButton("BLC Options", Modifier.weight(1f), press = PolyPlusOneConfigIntegration::openClientPreferences)
                        }
                        ReferencePauseButton("Save and Quit", Modifier.fillMaxWidth(), quit?.enabled == true) { quit?.press?.invoke() }
                    }
                }
                ReferencePauseButton(
                    "Reload Resources", Modifier.align(Alignment.BottomStart).padding(10.dp).width(265.dp),
                    press = reload,
                )
            }
        }
    }
}

@Composable
private fun ReferencePauseButton(
    label: String,
    modifier: Modifier,
    enabled: Boolean = true,
    accent: Boolean = false,
    press: () -> Unit,
) {
    val (interaction, hovered) = rememberSocialHover()
    val shape = ppShape(4.dp)
    val color = when {
        !enabled -> Color(0x6a202020)
        accent -> if (hovered) Color(0xff28cff5) else Color(0xff13bfea)
        hovered -> Color(0xa0434343)
        else -> Color(0x6b181818)
    }
    Box(
        modifier.height(40.dp).clip(shape).background(color).border(1.dp, Color(0x66ffffff), shape)
            .hoverable(interaction).then(if (enabled) Modifier.clickableWithSound(press) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        SocialText(label, fontSize = 19.sp, fontFamily = ReferenceMenuFont,
            color = if (enabled) Color.White else Color(0xffaaaaaa), maxLines = 1)
    }
}
