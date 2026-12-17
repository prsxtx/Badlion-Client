package org.polyfrost.polyplus.client.cosmetics

import org.oneclient.unified.runtime.UnifiedPlatform

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.polyfrost.polyplus.PolyPlusConstants
import org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig
import org.polyfrost.polyplus.client.utils.ClientPlatform
import org.polyfrost.polyplus.client.titans.TitansCapes
import org.polyfrost.polyplus.client.titans.TitansCloth
import org.polyfrost.polyplus.client.titans.TitansService
import org.badlion.titans.cosmetics.Selection
import java.util.UUID

//? if > 1.8.9 {
import com.mojang.authlib.GameProfile
import net.minecraft.client.Minecraft
import net.minecraft.resources.Identifier
//?}
//? if >= 1.21.10 {
import net.minecraft.core.ClientAsset
import net.minecraft.world.entity.player.PlayerSkin
//?} elif > 1.8.9 {
/*import net.minecraft.client.resources.PlayerSkin
*///?}

enum class CapeDecision {
    KEEP,
    POLYPLUS,
    TITANS,
    MOJANG,
    VANILLA,
    NONE,
}

object CapeResolver {
    private const val VANILLA_NAMESPACE = "minecraft"

    var localOverrideModId by mutableStateOf<String?>(null)
        private set

    // decide() runs for every getSkin call on the render thread; a plain mirror skips the snapshot read there.
    private var lastOverrideModId: String? = null

    val localOverrideModName: String?
        get() = localOverrideModId?.let { id ->
            UnifiedPlatform.loader().getModContainer(id).map { it.metadata.name }.orElse(id)
        }

    @JvmStatic
    fun decide(playerId: UUID, currentNamespace: String?): CapeDecision =
        decide(playerId, currentNamespace) { TitansCapes.resource(playerId) != null }

    private inline fun decide(playerId: UUID, currentNamespace: String?, hasCape: () -> Boolean): CapeDecision {
        val foreign = currentNamespace != null &&
            currentNamespace != VANILLA_NAMESPACE &&
            currentNamespace != PolyPlusConstants.ID
        val local = isLocal(playerId)
        if (local) {
            val modId = if (foreign) currentNamespace else null
            if (lastOverrideModId != modId) {
                lastOverrideModId = modId
                localOverrideModId = modId
            }
        }

        TitansCloth.observeCape(playerId, !foreign || PolyPlusCosmeticsConfig.forcePolyPlusCapes)
        if (foreign && !PolyPlusCosmeticsConfig.forcePolyPlusCapes) return CapeDecision.KEEP
        if (hasCape()) return CapeDecision.TITANS

        val mojangKnown = MojangCapeService.overridesLocalCape(playerId) ||
            (foreign && local && MojangCapeService.isLoaded())
        if (mojangKnown) {
            if (MojangCapeService.localCapeHidden()) return CapeDecision.NONE
            if (MojangCapeService.localCapeTexture() != null) return CapeDecision.MOJANG
        }
        return if (foreign && local) CapeDecision.VANILLA else CapeDecision.KEEP
    }

    //? if > 1.8.9 {
    @JvmStatic
    fun applyCape(playerId: UUID, profile: GameProfile, original: PlayerSkin): PlayerSkin =
        applyCapeForLook(playerId, profile, original, TitansService.profile(playerId), hideForCloth = true)

    internal fun applyCapeForLook(
        playerId: UUID, profile: GameProfile, original: PlayerSkin, look: Selection?, hideForCloth: Boolean,
    ): PlayerSkin {
        var cape: Identifier? = null
        val decision = decide(playerId, capeNamespace(original)) {
            cape = TitansCapes.resourceForLook(playerId, look)
            cape != null
        }
        return when (decision) {
            CapeDecision.POLYPLUS -> withCape(original, CosmeticAssetCache.getCapeTexture(playerId))
            CapeDecision.TITANS -> if (hideForCloth && TitansCloth.enabled(playerId)) withCapeFrom(original, null) else withCape(original, cape)
            CapeDecision.MOJANG -> withCape(original, MojangCapeService.localCapeTexture())
            CapeDecision.VANILLA -> withCapeFrom(original, vanillaSkin(profile))
            CapeDecision.NONE -> withCapeFrom(original, null)
            CapeDecision.KEEP -> original
        }
    }

    //? if >= 1.21.10 {
    internal fun isManagedCape(skin: PlayerSkin): Boolean = capeNamespace(skin) == PolyPlusConstants.ID
    internal fun withoutCape(skin: PlayerSkin): PlayerSkin = withCapeFrom(skin, null)
    //?}

    private fun vanillaSkin(profile: GameProfile): PlayerSkin? = runCatching {
        //? if >= 1.21.10 {
        Minecraft.getInstance().skinManager.createLookup(profile, false).get()
        //?} else {
        /*Minecraft.getInstance().skinManager.getInsecureSkin(profile)
        *///?}
    }.getOrNull()

    private fun capeNamespace(skin: PlayerSkin): String? =
        //? if >= 1.21.10 {
        skin.cape()?.texturePath()?.namespace
        //?} else {
        /*skin.capeTexture()?.namespace
        *///?}

    private fun withCape(original: PlayerSkin, cape: Identifier?): PlayerSkin {
        if (cape == null) return original
        //? if >= 1.21.10 {
        // The texture manager registered this exact path. The one-argument constructor
        // treats it as a resource ID and adds another "textures/" prefix and ".png" suffix.
        return PlayerSkin(original.body(), ClientAsset.ResourceTexture(cape, cape), original.elytra(), original.model(), original.secure())
        //?} else {
        /*return PlayerSkin(original.texture(), original.textureUrl(), cape, original.elytraTexture(), original.model(), original.secure())
        *///?}
    }

    private fun withCapeFrom(original: PlayerSkin, source: PlayerSkin?): PlayerSkin =
        //? if >= 1.21.10 {
        PlayerSkin(original.body(), source?.cape(), original.elytra(), original.model(), original.secure())
        //?} else {
        /*PlayerSkin(original.texture(), original.textureUrl(), source?.capeTexture(), original.elytraTexture(), original.model(), original.secure())
        *///?}
    //?}

    private fun isLocal(playerId: UUID): Boolean =
        runCatching { ClientPlatform.isLocalPlayerUuid(playerId) }.getOrDefault(false)
}
