@file:OptIn(ExperimentalOneConfigUiApi::class)

package org.polyfrost.polyplus.client.gui

import androidx.compose.runtime.Composable
import net.minecraft.client.gui.screens.TitleScreen
import org.polyfrost.oneconfig.api.ui.v1.ExperimentalOneConfigUiApi
import org.polyfrost.oneconfig.api.ui.v1.ModCardIcons
import org.polyfrost.oneconfig.api.ui.v1.ModsPageDecorator
import org.polyfrost.oneconfig.api.ui.v1.ModsPageDecorators
import org.polyfrost.oneconfig.api.ui.v1.OneConfigUI
import org.polyfrost.oneconfig.api.ui.v1.page.OneConfigPage
import org.polyfrost.oneconfig.api.ui.v1.page.OneConfigPages
import org.polyfrost.oneconfig.api.ui.v1.page.PageGroup
import org.polyfrost.oneconfig.api.ui.v1.page.PageText
import org.polyfrost.oneconfig.api.ui.v1.theme.OneConfigTheme
import org.polyfrost.polyplus.client.utils.ClientPlatform

object PolyPlusOneConfigIntegration {
    private const val MODS_PAGE = "oneconfig:mods"
    private const val BRAND_LOGO = "assets/polyplus/brand/badlion.svg"
    private const val MOD_ICONS = "assets/polyplus/modicons/"

    private val modIcons = setOf(
        "betterhurtcam", "betternightvision", "betterscreens", "blur", "confirmdisconnect", "crosshairtweaks",
        "custom-block-highlight", "droppeditemtweaks", "fastquit", "fovchanger", "freelook", "gammautils", "mountopacity",
        "numericalenchantments", "overlaytweaks", "rendertweaks", "sciophobia", "scrolltweaks", "shaketweaks",
        "simplenickhider", "smoothskies", "tooltipscroll", "waveycapes", "zoomify",
    )

    private val wardrobePage = object : OneConfigPage(
        "polyplus:wardrobe",
        PageText.translatable("polyplus.page.cosmetics", "Cosmetics"),
        "assets/polyplus/ico/stars.svg",
        PageGroup.PERSONALIZATION,
    ) {
        override val order: Int get() = 150

        @Composable
        override fun Content() = PolyPlusCosmeticsScreen()
    }

    private val modOrderToggle = object : ModsPageDecorator() {
        @Composable
        override fun Decorate(content: @Composable () -> Unit) = ModOrderToggle.Overlay(content)
    }

    private val performancePage = object : OneConfigPage(
        "polyplus:performance", PageText.literal("Performance"),
        "assets/polyplus/ico/stars.svg", PageGroup.MODS_AND_OPTIONS,
    ) {
        override val order: Int get() = 190
        @Composable override fun Content() = PerformanceScreen()
    }
    private val journalPage = object : OneConfigPage(
        "polyplus:journal", PageText.literal("Session & Notes"),
        "assets/polyplus/ico/stars.svg", PageGroup.MODS_AND_OPTIONS,
    ) {
        override val order: Int get() = 191
        @Composable override fun Content() = JournalScreen()
    }
    private val keyboardPage = object : OneConfigPage(
        "polyplus:keyboard-map", PageText.literal("Keyboard Map"),
        "assets/polyplus/ico/stars.svg", PageGroup.MODS_AND_OPTIONS,
    ) {
        override val order: Int get() = 192
        @Composable override fun Content() = KeyboardMapScreen()
    }
    private val supportPage = object : OneConfigPage(
        "polyplus:support", PageText.literal("Support"),
        "assets/polyplus/ico/stars.svg", PageGroup.ONECONFIG,
    ) {
        override val order: Int get() = 190
        @Composable override fun Content() = SupportScreen()
    }
    private val rankPreviewPage = object : OneConfigPage(
        "polyplus:rank-preview", PageText.literal("Rank Preview"),
        "assets/polyplus/ico/stars.svg", PageGroup.PERSONALIZATION,
    ) {
        override val order: Int get() = 192
        @Composable override fun Content() = RankPreviewScreen()
    }

    fun register() {
        org.polyfrost.polyplus.client.admin.AdminTools.initialize()
        if (OneConfigPages.byId(wardrobePage.id) == null) OneConfigPages.register(wardrobePage)
        if (OneConfigPages.byId(performancePage.id) == null) OneConfigPages.register(performancePage)
        if (OneConfigPages.byId(journalPage.id) == null) OneConfigPages.register(journalPage)
        if (OneConfigPages.byId(keyboardPage.id) == null) OneConfigPages.register(keyboardPage)
        if (OneConfigPages.byId(supportPage.id) == null) OneConfigPages.register(supportPage)
        if (OneConfigPages.byId(rankPreviewPage.id) == null) OneConfigPages.register(rankPreviewPage)
        ModsPageDecorators.register(modOrderToggle)
        ModCardIcons.register { modId, defaultIcon -> modCardIcon(modId, defaultIcon) }
        OneConfigTheme.overrideLogo(BRAND_LOGO)
    }

    @JvmStatic
    fun openCosmetics() = OneConfigUI.open(wardrobePage)

    fun openCosmeticsFromKeybind() {
        when (ClientPlatform.currentScreen()) {
            null, is TitleScreen, is PolyPlusMainMenuScreen -> openCosmetics()
            else -> Unit
        }
    }

    @JvmStatic
    fun openMods() = OneConfigUI.open(MODS_PAGE)

    @JvmStatic
    fun openSettings() = OneConfigUI.open()

    fun openClientPreferences() = OneConfigUI.open("oneconfig:preferences")

    private fun modCardIcon(modId: String, defaultIcon: String?): String? {
        val id = when (val base = modId.replaceFirst(Regex("(v\\d+)?\\.(json|toml)$"), "")) {
            "fullbright", "polyfullbright" -> "gammautils"
            "legacy_waveycapes" -> "waveycapes"
            "legacy_skin_layers", "legacy-skin-layers", "skinlayers3d" -> return null
            else -> base
        }
        if (id.startsWith("polyplus")) return MOD_ICONS + "polyplus.svg"
        return if (id in modIcons) "$MOD_ICONS$id.svg" else defaultIcon
    }
}
