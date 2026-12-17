package org.polyfrost.polyplus.client

import com.mojang.blaze3d.platform.InputConstants
import org.apache.logging.log4j.LogManager
import org.apache.logging.log4j.Logger
import org.badlion.client.AdminFeatures
import org.polyfrost.oneconfig.api.config.v1.Config
import org.polyfrost.oneconfig.api.config.v1.ConfigManager
import org.polyfrost.oneconfig.api.config.v1.Tree
import org.polyfrost.oneconfig.api.config.v1.annotations.Dropdown
import org.polyfrost.oneconfig.api.config.v1.annotations.Include
import org.polyfrost.oneconfig.api.config.v1.annotations.Keybind
import org.polyfrost.oneconfig.api.config.v1.annotations.Switch
import org.polyfrost.oneconfig.api.config.v1.annotations.Slider
import org.polyfrost.oneconfig.api.config.v1.annotations.Text
import org.polyfrost.oneconfig.api.config.v1.annotations.Button
import org.polyfrost.oneconfig.api.ui.v1.keybind.BindNotInScreen
import org.polyfrost.oneconfig.api.ui.v1.keybind.KeybindHelper
import org.polyfrost.oneconfig.api.ui.v1.keybind.KeybindManager
import org.polyfrost.oneconfig.api.ui.v1.keybind.KeyModifiers
import org.polyfrost.oneconfig.api.ui.v1.keybind.OneConfigKeybind
import org.polyfrost.polyplus.BackendUrl
import org.polyfrost.polyplus.PolyPlusConstants
import org.polyfrost.polyplus.client.emotes.EmoteWheelKeybind
import org.polyfrost.polyplus.client.features.OnboardingFeatures
import org.polyfrost.polyplus.client.features.LocalCombat
import org.polyfrost.polyplus.client.features.AdminCombatProfiles
import org.polyfrost.polyplus.client.gui.PolyPlusOneConfigIntegration
import org.polyfrost.polyplus.client.network.websocket.PolyConnection
import org.polyfrost.polyplus.client.privacy.PrivacyEnforcement
import org.polyfrost.polyplus.client.social.SocialOverlay
import org.polyfrost.polyplus.client.utils.ClientPlatform
import java.nio.file.Path

private val localCombatOptions = listOf(
    "localReach", "localReachDistance", "localReachThroughBlocks", "localNoHitDelay",
    "localVelocity", "localVelocityHorizontal", "localVelocityVertical",
    "localVelocityWeapons", "localVelocityOnlyClicking", "localVelocityOnlyTarget",
    "localReachWeapons", "localReachSword", "localReachAxe", "localReachStick",
    "localReachOnlySprinting", "localReachOnlyMoving", "localReachPlayers", "localReachMobs",
    "localReachExcludeTeam", "localReachExcludeFriends", "localReachCombo", "localReachComboMillis",
    "localReachKeyMode", "localReachKey", "localVelocityKeyMode", "localVelocityKey",
    "localVelocitySword", "localVelocityAxe", "localVelocityStick", "localVelocityGroundMode",
    "localVelocityMinimumImpulse", "localVelocitySeparateExplosions", "localVelocityExplosionHorizontal",
    "localVelocityExplosionVertical", "combatStatusHud", "combatDistanceHud", "combatVelocityDiagnostic",
    "combatProfileName", "saveCombatProfile", "loadCombatProfile", "deleteCombatProfile",
    "nextCombatProfile", "showCombatProfiles",
)

object PolyPlusConfig : Config("${PolyPlusConstants.ID}.json", PolyPlusConstants.DISPLAY_NAME, Category.OTHER) {
    @JvmStatic @Include var adminEagleBind = OneConfigKeybind(null, null, KeyModifiers.NONE, 0L) { true }
    @JvmStatic @Include var adminEagleBindAction = "Toggle"
    @JvmStatic @Include var adminKeepSprintBind = OneConfigKeybind(null, null, KeyModifiers.NONE, 0L) { true }
    @JvmStatic @Include var adminKeepSprintBindAction = "Toggle"
    @JvmStatic @Include var adminNoJumpDelayBind = OneConfigKeybind(null, null, KeyModifiers.NONE, 0L) { true }
    @JvmStatic @Include var adminNoJumpDelayBindAction = "Toggle"
    @JvmStatic @Include var adminNoHitDelayBind = OneConfigKeybind(null, null, KeyModifiers.NONE, 0L) { true }
    @JvmStatic @Include var adminNoHitDelayBindAction = "Toggle"
    // Shown exclusively in the live-authorized Admin Tools page.
    @JvmStatic @Include var adminFastBreakDamage = 0.8f
    @JvmStatic @Include var adminFastBreakOnlyTool = false
    @JvmStatic @Include var adminFastBreakMode = 0
    @JvmStatic @Include var adminAutoToolJson = "{}"
    @JvmStatic @Include var adminChamsJson = "{}"
    @JvmStatic @Include var adminEspJson = "{}"
    @JvmStatic @Include var adminChamsBind = OneConfigKeybind(null, null, KeyModifiers.NONE, 0L) { true }
    @JvmStatic @Include var adminChamsBindAction = "Toggle"
    @JvmStatic @Include var adminEspBind = OneConfigKeybind(null, null, KeyModifiers.NONE, 0L) { true }
    @JvmStatic @Include var adminEspBindAction = "Toggle"
    @JvmStatic @Include var adminTriggerBotJson = "{}"
    @JvmStatic @Include var adminTargetsJson = "{}"
    @JvmStatic @Include var adminAimbotJson = "{}"
    @JvmStatic @Include var adminBacktrackJson = "{}"
    @JvmStatic @Include var adminTickBaseJson = "{}"
    @JvmStatic @Include var adminScaffoldJson = "{}"
    @JvmStatic @Include var adminScaffoldBind = OneConfigKeybind(null, null, KeyModifiers.NONE, 0L) { true }
    @JvmStatic @Include var adminScaffoldBindAction = "Toggle"

    @JvmStatic @Include var adminTpAuraJson = "{}"
    @JvmStatic @Include var adminTpAuraBind = OneConfigKeybind(null, null, KeyModifiers.NONE, 0L) { true }
    @JvmStatic @Include var adminTpAuraBindAction = "Toggle"
    @JvmStatic @Include var adminTickBaseBind = OneConfigKeybind(null, null, KeyModifiers.NONE, 0L) { true }
    @JvmStatic @Include var adminTickBaseBindAction = "Toggle"
    @JvmStatic @Include var adminBacktrackBind = OneConfigKeybind(null, null, KeyModifiers.NONE, 0L) { true }
    @JvmStatic @Include var adminBacktrackBindAction = "Toggle"
    @JvmStatic @Include var adminAimbotBind = OneConfigKeybind(null, null, KeyModifiers.NONE, 0L) { true }
    @JvmStatic @Include var adminAimbotBindAction = "Toggle"
    @JvmStatic @Include var adminAutoToolBind = OneConfigKeybind(null, null, KeyModifiers.NONE, 0L) { true }
    @JvmStatic @Include var adminAutoToolBindAction = "Toggle"
    @JvmStatic @Include var adminFastBreakBind = OneConfigKeybind(null, null, KeyModifiers.NONE, 0L) { true }
    @JvmStatic @Include var adminFastBreakBindAction = "Toggle"
    @JvmStatic @Include var adminTriggerBotBind = OneConfigKeybind(null, null, KeyModifiers.NONE, 0L) { true }
    @JvmStatic @Include var adminTriggerBotBindAction = "Toggle"

    @Transient
    private val LOGGER = LogManager.getLogger()

    @JvmStatic @Include
    var defaultSettingsApplied = false

    @JvmStatic @Include
    var appliedDefaults = ""

    @JvmStatic @Include
    var modOrderSeed = ""

    @JvmStatic @Include
    var pylonRawInput: Boolean? = null

    @JvmStatic @Include
    var alphabeticalModOrder = false

    @JvmStatic @Include
    var onboardingCompleted = false

    @JvmStatic @Include
    var onboardingFeaturesApplied = false

    @JvmStatic @Include
    var onboardingSprintApplied = false

    @JvmStatic @Include
    var onboardingPolyBlurApplied = false

    @JvmStatic @Include
    var onboardingModSettingsVersion = 0

    @JvmStatic @Include
    var adaptiveBlurApplied = false

    @JvmStatic @Include
    var animatiumItemPositionReset = false

    @JvmStatic @Include
    var itemPhysicDefaultApplied = false

    @JvmStatic @Include
    var jvmAdviceShownAt = 0L

    @JvmStatic @Include
    var ignoredBadMods = ""

    @JvmStatic
    @Switch(
        title = "RAM Analysis Notifications",
        description = "Check how much memory this pack actually needs and suggest a change when the current allocation is hurting performance. Shown at most once every two days.",
    )
    var ramAdviceNotifications = true

    @JvmStatic
    @Switch(
        title = "Problematic Mod Warnings",
        description = "Warn on startup when an installed mod is on Badlion Client's list of mods known to cause crashes or conflicts.",
    )
    var badModWarnings = true

    @JvmStatic @Include
    var dynamicFov = true

    @JvmStatic @Include
    var onboardingLightTheme = false

    @JvmStatic @Include
    var onboardingUiStyle = 0

    @JvmStatic @Include
    var onboardingToggleSprint = true

    @JvmStatic @Include
    var onboardingMotionBlurMode = -1

    @JvmStatic @Include
    var onboardingMotionBlur = 3

    @JvmStatic @Include
    var onboardingGuiScale = 0

    @JvmStatic @Include
    var onboardingBetterGrassMode = 0

    @JvmStatic @Include
    var onboardingBetterGrassSettled = false

    @JvmStatic @Include
    var onboardingFireOverlayHeight = 0.0

    @JvmStatic @Include
    var onboardingFireOverlayOpacity = OnboardingFeatures.FIRE_OPACITY_VANILLA

    @JvmStatic @Include
    var onboardingShieldHeight = 0f

    @JvmStatic @Include
    var onboardingFireOverlaySettled = false

    @JvmStatic @Include
    var onboardingShieldHeightSettled = false

    @JvmStatic @Include
    var onboardingHorseOpacity = 100f

    @JvmStatic @Include
    var onboardingMountOpacitySettled = false

    @JvmStatic @Include
    var onboardingWaveyCapes = false

    @JvmStatic @Include
    var onboardingWaveyCapesSettled = false

    @JvmStatic @Include
    var onboardingSkinLayers = false

    @JvmStatic @Include
    var onboardingSkinLayersSettled = false

    @JvmStatic @Include
    var onboardingDynamicLightsMode = 0

    @JvmStatic @Include
    var onboardingDynamicLightsSettled = false

    @JvmStatic @Include
    var onboardingGuidesShown = 0

    /** Gamma Utils' brightness as the mod stores it, where 100 is vanilla maximum. */
    @JvmStatic @Include
    var onboardingGamma = 100f

    @JvmStatic @Include
    var onboardingGammaToggled = 1500f

    @JvmStatic @Include
    var onboardingGammaSmooth = false

    @JvmStatic @Include
    var onboardingGammaSettled = false

    @JvmStatic @Include
    var onboardingBlockHighlightConfig = ""

    @JvmStatic @Include
    var onboardingBlockHighlightSettled = false

    @JvmStatic
    @Switch(
        title = "Replace Pause Menu LAN Button",
        description = "Replace the vanilla 'Open to LAN' pause menu button with the Badlion Client Host World flow, for hosting your current world over EOS P2P.",
        category = "Multiplayer",
    )
    var replacePauseLanButton = true

    @JvmStatic
    val showPolyPlusIndicator: Boolean get() = true

    @JvmStatic
    @Switch(
        title = "Chat Emoji",
        description = "Render :shortcode: and unicode emoji (e.g. :sob:) as Twemoji images in chat, and suggest them as you type.",
    )
    var showChatEmoji = true

    @JvmStatic
    @Switch(
        title = "Disable Narrator While Muted",
        description = "Skip the narrator entirely while Master or Voice/Speech volume is 0% to prevent lagspikes.",
    )
    var disableNarratorWhileMuted = true

    @JvmStatic
    @Switch(
        title = "Automatically Refresh Session",
        description = "Automatically refresh your Microsoft account session when it expires.",
    )
    var autoRefreshSession = true

    @JvmStatic
    @Switch(
        title = "Accept Terms of Service & Privacy Policy",
        description = "Required for crash reporting and online features (cosmetics, client indicator, etc.). ",
        category = "Privacy",
    )
    var acceptedLegalTerms = true

    @Keybind(
        title = "Socials Menu",
        subcategory = "Keybinds",
        description = "Open the Badlion Client Socials menu",
    )
    var socialsMenuKeybind = OneConfigKeybind(intArrayOf(InputConstants.KEY_P), null, KeyModifiers.SHIFT, 0L) { state ->
        if (state) {
            SocialOverlay.toggle()
        }
        true
    }

    @Keybind(
        title = "Emote Wheel",
        subcategory = "Keybinds",
        description = "Open the Badlion Client Emote Wheel",
    )
    var emoteWheelKeybind = OneConfigKeybind(null, null, KeyModifiers.NONE, 0L) { state ->
        EmoteWheelKeybind.onKeybindState(state)
        true
    }

    @Keybind(
        title = "Open Cosmetics",
        subcategory = "Keybinds",
        description = "Open the Cosmetics menu",
    )
    var wardrobeKeybind = OneConfigKeybind(null, null, KeyModifiers.NONE, 0L) { state ->
        if (state) {
            PolyPlusOneConfigIntegration.openCosmeticsFromKeybind()
        }
        true
    }

    @Keybind(title = "Spray Wheel", subcategory = "Keybinds", description = "Choose a spray to place on a block.")
    var titansSprayWheel = OneConfigKeybind(intArrayOf(InputConstants.KEY_K), null, KeyModifiers.NONE, 0L) { state ->
        if (state && ClientPlatform.currentScreen() == null) ClientPlatform.runOnMain {
            org.polyfrost.polyplus.client.titans.TitansSprays.openWheel()
        }
        true
    }

    @Keybind(title = "Next Titans Outfit", subcategory = "Keybinds", description = "Cycle saved local outfits while in a world. Unbound until you choose a key.")
    var nextTitansOutfitKeybind = OneConfigKeybind(null, null, KeyModifiers.NONE, 0L) { state ->
        if (state && ClientPlatform.currentScreen() == null) ClientPlatform.runOnMain {
            if (net.minecraft.client.Minecraft.getInstance().player != null) org.polyfrost.polyplus.client.titans.TitansOutfits.cycle()
        }
        true
    }

    @Switch(title = "ToolGuard", description = "Stop using a nearly broken held item. Does not move or replace items.", subcategory = "Comfort")
    var titansToolGuard = false

    @Slider(title = "ToolGuard: Remaining Durability", min = 1f, max = 100f, step = 1f, subcategory = "Comfort")
    var titansToolGuardRemaining = 5

    @Switch(title = "AutoRespawn", description = "Use the normal respawn action once when the death screen appears. Hardcore choices stay manual.", subcategory = "Comfort")
    var titansAutoRespawn = false

    @Slider(title = "Respawn Delay (ms)", min = 0f, max = 5000f, step = 100f, subcategory = "Comfort")
    var titansRespawnDelay = 500

    @Include
    @Volatile var localCombatHostedMultiplayer = false

    @Switch(title = "Reach", description = "Extend melee targeting in singleplayer and multiplayer.", subcategory = "Admin Combat")
    @Volatile var localReach = false

    @Slider(title = "Reach (blocks)", min = 3f, max = 6f, step = 0.1f, subcategory = "Admin Combat")
    @Volatile var localReachDistance = 4.5f

    @Switch(title = "Reach Through Blocks", description = "Allow Reach to target living entities behind blocks.", subcategory = "Admin Combat")
    @Volatile var localReachThroughBlocks = false

    @Switch(title = "No Hit Delay", description = "Remove the local click cooldown after a missed swing in singleplayer and multiplayer.", subcategory = "Admin Combat")
    @Volatile var localNoHitDelay = false

    @Switch(title = "Velocity", description = "Scale incoming knockback in singleplayer and multiplayer.", subcategory = "Admin Combat")
    @Volatile var localVelocity = false

    @Slider(title = "Horizontal knockback (%)", min = 0f, max = 100f, step = 1f, subcategory = "Admin Combat")
    @Volatile var localVelocityHorizontal = 100

    @Slider(title = "Vertical knockback (%)", min = 0f, max = 100f, step = 1f, subcategory = "Admin Combat")
    @Volatile var localVelocityVertical = 100

    @Switch(title = "Weapons", description = "Apply Velocity only while holding a stick, sword, or axe in the main hand.", subcategory = "Admin Combat")
    @Volatile var localVelocityWeapons = false

    @Switch(title = "Only Clicking", description = "Apply Velocity only while the attack binding is held down.", subcategory = "Admin Combat")
    @Volatile var localVelocityOnlyClicking = false

    @Switch(title = "Only Target", description = "Apply Velocity only while the crosshair is on a living entity.", subcategory = "Admin Combat")
    @Volatile var localVelocityOnlyTarget = false

    @Switch(title = "Reach Weapons Only", subcategory = "Reach Filters")
    @Volatile var localReachWeapons = false
    @Switch(title = "Reach Sword", subcategory = "Reach Filters")
    @Volatile var localReachSword = true
    @Switch(title = "Reach Axe", subcategory = "Reach Filters")
    @Volatile var localReachAxe = true
    @Switch(title = "Reach Stick", subcategory = "Reach Filters")
    @Volatile var localReachStick = true
    @Switch(title = "Reach Only Sprinting", subcategory = "Reach Filters")
    @Volatile var localReachOnlySprinting = false
    @Switch(title = "Reach Only Moving", subcategory = "Reach Filters")
    @Volatile var localReachOnlyMoving = false
    @Switch(title = "Reach Players", subcategory = "Reach Filters")
    @Volatile var localReachPlayers = true
    @Switch(title = "Reach Mobs", subcategory = "Reach Filters")
    @Volatile var localReachMobs = true
    @Switch(title = "Reach Exclude Teammates", subcategory = "Reach Filters")
    @Volatile var localReachExcludeTeam = false
    @Switch(title = "Reach Exclude Friends", description = "Exclude friends from the Badlion social lists.", subcategory = "Reach Filters")
    @Volatile var localReachExcludeFriends = false
    @Switch(title = "Reach Combo Mode", description = "Enable extended reach after a confirmed hit. Further confirmed hits renew the timer.", subcategory = "Reach Filters")
    @Volatile var localReachCombo = false
    @Slider(title = "Combo Window (ms)", min = 100f, max = 3000f, step = 50f, subcategory = "Reach Filters")
    @Volatile var localReachComboMillis = 750

    @Dropdown(title = "Reach Key Mode", options = ["Always", "Hold", "Toggle"], subcategory = "Combat Keybinds")
    @Volatile var localReachKeyMode = 0
    @Keybind(title = "Reach Activation Key", subcategory = "Combat Keybinds")
    var localReachKey = KeybindHelper.builder().build()
    @Dropdown(title = "Velocity Key Mode", options = ["Always", "Hold", "Toggle"], subcategory = "Combat Keybinds")
    @Volatile var localVelocityKeyMode = 0
    @Keybind(title = "Velocity Activation Key", subcategory = "Combat Keybinds")
    var localVelocityKey = KeybindHelper.builder().build()

    @Switch(title = "Velocity Sword", subcategory = "Velocity Filters")
    @Volatile var localVelocitySword = true
    @Switch(title = "Velocity Axe", subcategory = "Velocity Filters")
    @Volatile var localVelocityAxe = true
    @Switch(title = "Velocity Stick", subcategory = "Velocity Filters")
    @Volatile var localVelocityStick = true
    @Dropdown(title = "Velocity Ground State", options = ["Any", "Ground Only", "Air Only"], subcategory = "Velocity Filters")
    @Volatile var localVelocityGroundMode = 0
    @Slider(title = "Minimum Impulse (blocks/tick)", min = 0f, max = 2f, step = 0.01f, subcategory = "Velocity Filters")
    @Volatile var localVelocityMinimumImpulse = 0f
    @Switch(title = "Separate Explosion Values", subcategory = "Velocity Explosions")
    @Volatile var localVelocitySeparateExplosions = false
    @Slider(title = "Explosion Horizontal (%)", min = 0f, max = 100f, step = 1f, subcategory = "Velocity Explosions")
    @Volatile var localVelocityExplosionHorizontal = 100
    @Slider(title = "Explosion Vertical (%)", min = 0f, max = 100f, step = 1f, subcategory = "Velocity Explosions")
    @Volatile var localVelocityExplosionVertical = 100

    @Switch(title = "Combat Status HUD", description = "Show the activation state and the reason for an inactive filter.", subcategory = "Combat HUD")
    var combatStatusHud = false
    @Switch(title = "Reach Distance HUD", subcategory = "Combat HUD")
    var combatDistanceHud = false
    @Switch(title = "Velocity Diagnostic HUD", description = "Show recent incoming and applied movement.", subcategory = "Combat HUD")
    @Volatile var combatVelocityDiagnostic = false

    @Text(title = "Combat Profile Name", subcategory = "Combat Profiles")
    var combatProfileName = "Default"
    @Include var combatProfilesJson = "{}"
    @Button(title = "Save Combat Profile", text = "Save", subcategory = "Combat Profiles")
    fun saveCombatProfile() = AdminCombatProfiles.save()
    @Button(title = "Load Combat Profile", text = "Load", subcategory = "Combat Profiles")
    fun loadCombatProfile() = AdminCombatProfiles.load()
    @Button(title = "Delete Combat Profile", text = "Delete", subcategory = "Combat Profiles")
    fun deleteCombatProfile() = AdminCombatProfiles.delete()
    @Button(title = "Next Combat Profile", text = "Next", subcategory = "Combat Profiles")
    fun nextCombatProfile() = AdminCombatProfiles.next()
    @Button(title = "Saved Combat Profiles", text = "Show", subcategory = "Combat Profiles")
    fun showCombatProfiles() = AdminCombatProfiles.show()

    private var registeredReachKey: OneConfigKeybind? = null
    private var registeredVelocityKey: OneConfigKeybind? = null

    internal fun refreshCombatKeybinds() {
        // AdminBindings owns input capture and dispatch for these saved bindings.
        // Keep the existing Always/Hold/Toggle settings and avoid double dispatch.
        registeredReachKey?.let(KeybindManager::unregister); registeredReachKey = null
        registeredVelocityKey?.let(KeybindManager::unregister); registeredVelocityKey = null
        LocalCombat.resetTransientState()
    }

    private fun replaceCombatKey(old: OneConfigKeybind?, key: OneConfigKeybind,
                                 action: (Boolean) -> Boolean): OneConfigKeybind? {
        old?.let(KeybindManager::unregister)
        if (!key.isBound) return null
        return BindNotInScreen(key.keyCodes, key.mouseBtns, key.mods, key.durationNanos, action)
            .also(KeybindManager::register)
    }

    @Dropdown(title = "API URL", description = "The URL used for the Badlion Client API. Only change if you know what you're doing.")
    var apiUrl: BackendUrl = BackendUrl.PRODUCTION
        get() = if (PolyPlusConstants.IS_DEV_ENV) field else BackendUrl.PRODUCTION

    private var localCombatVisible = false

    internal fun refreshLocalCombatOptions() {
        val visible = AdminFeatures.enabled()
        if (localCombatVisible == visible) return
        localCombatVisible = visible
        localCombatOptions.forEach { getProperty(it)?.revaluateDisplay() }
    }

    init {
        hideIf("apiUrl") { !PolyPlusConstants.IS_DEV_ENV }
        localCombatOptions.forEach { option -> hideIf(option) { !localCombatVisible } }
        addCallback("localReachKey") { refreshCombatKeybinds() }
        addCallback("localVelocityKey") { refreshCombatKeybinds() }
        addCallback("localReachKeyMode") { LocalCombat.resetTransientState() }
        addCallback("localVelocityKeyMode") { LocalCombat.resetTransientState() }
        refreshCombatKeybinds()

        addCallback("acceptedLegalTerms") {
            PrivacyEnforcement.onConfigChanged(acceptedLegalTerms)
        }

        addCallback("apiUrl") {
            LOGGER.info("API URL changed to $apiUrl, refreshing API data...")
            PolyConnection.reconnect()
            PolyPlusClient.refresh()
        }
    }
}

/** Folds the pre-split polyplus.json into one of the configs made out of it. */
internal fun loadLegacyPolyPlusOptions(label: String, logger: Logger, load: (Path) -> Unit) {
    runCatching {
        Tree.beginFailureCollection()
        try {
            load(ConfigManager.active().folder.resolve("${PolyPlusConstants.ID}.json"))
        } finally {
            val failed = Tree.endFailureCollection()
            if (failed.isNotEmpty()) logger.warn("Left {} $label option(s) at their default", failed)
        }
    }.onFailure { logger.warn("Could not migrate $label options from the legacy PolyPlus config", it) }
}
