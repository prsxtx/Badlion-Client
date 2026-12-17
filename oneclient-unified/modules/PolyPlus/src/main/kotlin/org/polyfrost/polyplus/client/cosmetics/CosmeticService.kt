package org.polyfrost.polyplus.client.cosmetics

import org.polyfrost.polyplus.client.network.http.responses.BodySlot
import org.polyfrost.polyplus.client.titans.TitansEmotes
import org.polyfrost.polyplus.client.titans.TitansService
import org.polyfrost.polyplus.client.utils.ClientPlatform

/** Compatibility for the shared wheel and preview adapters, backed by the Adin service. */
object CosmeticService {
    suspend fun equipEmote(emoteId: Int): Result<Unit> = runCatching {
        val id = requireNotNull(TitansEmotes.id(emoteId)) { "Choose an emote in Cosmetics." }
        ClientPlatform.runOnMain { TitansService.select("emote", id) }
    }

    suspend fun setParticleColor(color: Int?): Result<Unit> = runCatching {
        ClientPlatform.runOnMain {
            TitansService.equip(TitansService.selection().withLinkedColor(color ?: 0xFFFFFF))
        }
    }

    suspend fun clearEmote(): Result<Unit> = stopEmote()

    suspend fun equip(cosmeticId: Int, slot: BodySlot? = null): Result<Unit> =
        Result.failure(IllegalArgumentException("Choose the cosmetic by name in Cosmetics."))

    suspend fun clearSlot(slot: BodySlot): Result<Unit> = runCatching {
        val kind = when (slot) {
            BodySlot.Cape -> "cape"
            BodySlot.Wings -> "wings"
            BodySlot.Hat, BodySlot.Backpack -> "hat"
            BodySlot.Shoulder -> "companion"
            else -> null
        }
        if (kind != null) ClientPlatform.runOnMain { TitansService.select(kind, null) }
    }

    fun playEmote(emoteId: Int): Result<Unit> = runCatching {
        val id = requireNotNull(TitansEmotes.id(emoteId)) { "Choose an emote in Cosmetics." }
        ClientPlatform.runOnMainSync { check(TitansEmotes.play(id)) { "Join a world to play an emote." } }
    }

    fun stopEmote(): Result<Unit> = runCatching {
        ClientPlatform.runOnMain { TitansEmotes.stop() }
    }

    suspend fun syncLocalActive(): Result<Unit> = runCatching {
        ClientPlatform.runOnMain { TitansService.refresh() }
    }
}
