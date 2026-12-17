package org.polyfrost.polyplus.client

import org.apache.logging.log4j.LogManager
import org.polyfrost.oneconfig.api.config.v1.Config
import org.polyfrost.oneconfig.api.config.v1.annotations.Dropdown
import org.polyfrost.oneconfig.api.config.v1.annotations.Include
import org.polyfrost.oneconfig.api.config.v1.annotations.Switch
import org.polyfrost.oneconfig.api.config.v1.annotations.Slider
import org.polyfrost.oneconfig.api.config.v1.annotations.Text
import org.polyfrost.polyplus.PolyPlusConstants
import org.polyfrost.polyplus.client.network.http.responses.BodySlot
import org.polyfrost.polyplus.client.social.FriendsRepository
import org.polyfrost.polyplus.client.utils.ClientPlatform
import java.util.UUID

object PolyPlusCosmeticsConfig : Config(
    "${PolyPlusConstants.ID}-cosmetics.json",
    "Cosmetics (Badlion Client)",
    Category.OTHER,
) {
    @Transient
    private val LOGGER = LogManager.getLogger()

    @JvmStatic @Include
    var migratedFromLegacyConfig = false

    @JvmStatic
    val titansEnabled: Boolean get() = true

    @JvmStatic @Switch(title = "Share My Look", description = "Show your selected cosmetics to other Badlion Client players.", subcategory = "Cosmetics")
    var titansShareLook = true

    @JvmStatic @Switch(title = "Show Other Players' Cosmetics", subcategory = "Cosmetics")
    var titansShowOthers = true

    @JvmStatic
    val titansEndpoint: String get() = "https://169.58.79.130"

    @JvmStatic @Include var titansLook = "{}"
    @JvmStatic @Include var titansCosmeticsOwner = ""
    @JvmStatic @Include var titansAccountCosmetics = "{}"
    @JvmStatic @Include var titansAccountCosmeticsRecovery = ""
    @JvmStatic @Include var titansFavorites = arrayOf<String>()
    @JvmStatic @Include var titansOutfits = "[]"
    @JvmStatic @Include var titansActiveOutfit = ""
    @JvmStatic @Include var titansLinkedPalette = false
    @JvmStatic @Include var titansSpray = "spray_0"
    @JvmStatic @Include var titansCameraPaths = "[[],[],[]]"
    @JvmStatic @Include var wardrobeQuery = ""
    @JvmStatic @Include var wardrobeCategory = "hat"
    @JvmStatic @Include var wardrobeSort = 0
    @JvmStatic @Include var wardrobeFavoritesOnly = false
    @JvmStatic @Include var serverNotes = "{}"
    @JvmStatic @Include var localWaypoints = "{}"
    @JvmStatic @Switch(title = "Waypoint distances", description = "Show the five nearest local waypoints for this account, server and dimension.", subcategory = "Performance and Rendering") var waypointsHud = false
    @JvmStatic @Include var wardrobeSeenAt = "{}"
    @JvmStatic @Switch(title = "Performance overlay", description = "Show frame times, process CPU, native GPU frame timing when available, and heap use. Summaries refresh twice per second.", subcategory = "Performance and Rendering") var performanceHud = false
    @JvmStatic @Switch(title = "Focus while playing", description = "Keep informational client notifications in the notification center while playing. Errors, progress and actionable prompts stay visible.", subcategory = "Notifications") var focusWhilePlaying = false
    @JvmStatic @Switch(title = "Controller", description = "Enable Windows XInput controller input while Minecraft is focused.", subcategory = "Controller") var controllerEnabled = false
    @JvmStatic @Dropdown(title = "Controller slot", options = ["1", "2", "3", "4"], subcategory = "Controller") var controllerDevice = 0
    @JvmStatic @Dropdown(title = "Controller profile", options = ["A: Jump / B: Sneak", "B: Jump / A: Sneak", "Custom buttons"], subcategory = "Controller") var controllerProfile = 0
    @JvmStatic @Dropdown(title = "Custom jump", options = ["A", "B", "X", "Y", "LB", "RB", "Left stick", "Right stick", "Back", "Disabled"], subcategory = "Controller") var controllerJump = 0
    @JvmStatic @Dropdown(title = "Custom sneak", options = ["A", "B", "X", "Y", "LB", "RB", "Left stick", "Right stick", "Back", "Disabled"], subcategory = "Controller") var controllerSneak = 1
    @JvmStatic @Dropdown(title = "Custom sprint", options = ["A", "B", "X", "Y", "LB", "RB", "Left stick", "Right stick", "Back", "Disabled"], subcategory = "Controller") var controllerSprint = 6
    @JvmStatic @Dropdown(title = "Custom attack", options = ["Right trigger", "Left trigger", "A", "B", "X", "Y", "LB", "RB", "Disabled"], subcategory = "Controller") var controllerAttack = 0
    @JvmStatic @Dropdown(title = "Custom use item", options = ["Right trigger", "Left trigger", "A", "B", "X", "Y", "LB", "RB", "Disabled"], subcategory = "Controller") var controllerUse = 1
    @JvmStatic @Slider(title = "Stick dead zone", min = .05f, max = .8f, step = .05f, subcategory = "Controller") var controllerDeadZone = .2f
    @JvmStatic @Slider(title = "Look speed (degrees/second)", min = 30f, max = 360f, step = 10f, subcategory = "Controller") var controllerSensitivity = 180
    @JvmStatic @Switch(title = "Invert controller Y", subcategory = "Controller") var controllerInvertY = false

    @JvmStatic @Switch(title = "Show Other Players' Sprays", subcategory = "Cosmetics")
    var titansShowSprays = true

    @JvmStatic @Dropdown(title = "Cosmetic Quality", options = ["Automatic", "High", "Low"], subcategory = "Performance and Rendering")
    var titansQuality = 0

    @JvmStatic @Slider(title = "Maximum Players with Cosmetics", min = 4f, max = 64f, step = 1f, subcategory = "Performance and Rendering")
    var titansMaxPlayers = 32

    @JvmStatic @Switch(title = "Sword and Bow Cosmetic Models", subcategory = "Performance and Rendering")
    var titansItemModels = true

    @JvmStatic @Switch(title = "Cosmetic Items in Inventory", subcategory = "Performance and Rendering")
    var titansItemsInInventory = true

    @JvmStatic @Slider(title = "Cape Animation (FPS)", min = 1f, max = 60f, step = 1f, subcategory = "Performance and Rendering")
    var titansCapeFps = 10

    @JvmStatic @Switch(title = "Cloth Cape Simulation", description = "Simulate cape movement on nearby players.", subcategory = "Performance and Rendering")
    var titansClothCapes = false

    @JvmStatic @Switch(title = "Cosmetic Shield on Empty Arm", subcategory = "Performance and Rendering")
    var titansShowShields = true

    @JvmStatic @Switch(title = "Hologram Messages", subcategory = "Performance and Rendering")
    var titansHolograms = true

    @JvmStatic @Switch(title = "Show My Hologram", subcategory = "Performance and Rendering")
    var titansOwnHologram = true

    @JvmStatic
    val titansNametagRanks: Boolean get() = true

    @JvmStatic @Dropdown(title = "Nametag Icon Side", options = ["Left", "Right"], subcategory = "Rank Icons")
    var titansNametagSide = 0

    @JvmStatic @Slider(title = "Nametag Icon Size (GUI px)", min = 4f, max = 16f, step = 1f, subcategory = "Rank Icons")
    var titansNametagSize = 8

    @JvmStatic @Slider(title = "Nametag Icon Gap (GUI px)", min = 0f, max = 12f, step = 1f, subcategory = "Rank Icons")
    var titansNametagGap = 2

    @JvmStatic
    val titansTabRanks: Boolean get() = true

    @JvmStatic @Dropdown(title = "TAB Icon Side", options = ["Left", "Right"], subcategory = "Rank Icons")
    var titansTabSide = 0

    @JvmStatic @Slider(title = "TAB Icon Size (GUI px)", min = 4f, max = 16f, step = 1f, subcategory = "Rank Icons")
    var titansTabSize = 8

    @JvmStatic @Slider(title = "TAB Icon Gap (GUI px)", min = 0f, max = 12f, step = 1f, subcategory = "Rank Icons")
    var titansTabGap = 2

    @JvmStatic
    @Switch(
        title = "Hide Head Cosmetics With Helmet",
        description = "Automatically hide hat cosmetics when a helmet is equipped to avoid clipping.",
    )
    var hideHeadCosmeticsWithHelmet = false

    @JvmStatic
    @Switch(
        title = "Hide Feet Cosmetics With Boots",
        description = "Automatically hide boots cosmetics when boots are equipped to avoid clipping.",
    )
    var hideFeetCosmeticsWithBoots = true

    @JvmStatic
    @Switch(
        title = "Force Badlion Client Capes",
        description = "Show the capes picked in Cosmetics even when another mod sets its own cape.",
    )
    var forcePolyPlusCapes = false

    @JvmStatic
    @Dropdown(
        title = "Capes",
        description = "Choose whose capes you can see.",
        options = ["Everyone", "Friends Only", "Self", "No One"],
        subcategory = "Visibility",
    )
    var capesVisibility: CosmeticVisibility = CosmeticVisibility.EVERYONE

    @JvmStatic
    @Dropdown(
        title = "Wings",
        description = "Choose whose wings you can see.",
        options = ["Everyone", "Friends Only", "Self", "No One"],
        subcategory = "Visibility",
    )
    var wingsVisibility: CosmeticVisibility = CosmeticVisibility.EVERYONE

    @JvmStatic
    @Dropdown(
        title = "Gloves",
        description = "Choose whose glove cosmetics you can see.",
        options = ["Everyone", "Friends Only", "Self", "No One"],
        subcategory = "Visibility",
    )
    var glovesVisibility: CosmeticVisibility = CosmeticVisibility.EVERYONE

    @JvmStatic
    @Dropdown(
        title = "Hats",
        description = "Choose whose hat cosmetics you can see.",
        options = ["Everyone", "Friends Only", "Self", "No One"],
        subcategory = "Visibility",
    )
    var hatsVisibility: CosmeticVisibility = CosmeticVisibility.EVERYONE

    @JvmStatic
    @Dropdown(
        title = "Boots",
        description = "Choose whose boots cosmetics you can see.",
        options = ["Everyone", "Friends Only", "Self", "No One"],
        subcategory = "Visibility",
    )
    var bootsVisibility: CosmeticVisibility = CosmeticVisibility.EVERYONE

    @JvmStatic
    @Dropdown(
        title = "Backs",
        description = "Choose whose back cosmetics you can see.",
        options = ["Everyone", "Friends Only", "Self", "No One"],
        subcategory = "Visibility",
    )
    var backsVisibility: CosmeticVisibility = CosmeticVisibility.EVERYONE

    @JvmStatic
    @Dropdown(
        title = "Shoulders",
        description = "Choose whose shoulder cosmetics you can see.",
        options = ["Everyone", "Friends Only", "Self", "No One"],
        subcategory = "Visibility",
    )
    var shouldersVisibility: CosmeticVisibility = CosmeticVisibility.EVERYONE

    @JvmStatic
    @Dropdown(
        title = "Auras",
        description = "Choose whose auras you can see.",
        options = ["Everyone", "Friends Only", "Self", "No One"],
        subcategory = "Visibility",
    )
    var aurasVisibility: CosmeticVisibility = CosmeticVisibility.EVERYONE

    @JvmStatic
    fun isVisible(slot: BodySlot, owner: UUID): Boolean = when (visibilityFor(slot)) {
        CosmeticVisibility.EVERYONE -> true
        CosmeticVisibility.FRIENDS -> isSelf(owner) || FriendsRepository.isFriend(owner)
        CosmeticVisibility.SELF -> isSelf(owner)
        CosmeticVisibility.NOBODY -> false
    }

    private fun visibilityFor(slot: BodySlot): CosmeticVisibility = when (slot) {
        BodySlot.Cape -> capesVisibility
        BodySlot.Wings -> wingsVisibility
        BodySlot.LeftHand, BodySlot.RightHand -> glovesVisibility
        BodySlot.Hat -> hatsVisibility
        BodySlot.Boots -> bootsVisibility
        BodySlot.Backpack -> backsVisibility
        BodySlot.Shoulder -> shouldersVisibility
        BodySlot.Aura -> aurasVisibility
        BodySlot.Glasses, BodySlot.Pet, BodySlot.Unknown -> CosmeticVisibility.EVERYONE
    }

    private fun isSelf(owner: UUID): Boolean =
        runCatching { ClientPlatform.isLocalPlayerUuid(owner) }.getOrDefault(false)

    init {
        preload()
        migrateFromLegacyConfig()
    }

    private fun migrateFromLegacyConfig() {
        if (migratedFromLegacyConfig) return
        loadLegacyPolyPlusOptions("cosmetics", LOGGER, ::loadFrom)
        migratedFromLegacyConfig = true
        save()
    }
}
