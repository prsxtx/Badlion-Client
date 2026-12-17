package org.polyfrost.polyplus.client.emotes

//? if > 1.8.9 {
import net.minecraft.client.player.AbstractClientPlayer
//?} else {
/*import net.minecraft.client.entity.living.player.ClientPlayerEntity as AbstractClientPlayer
*///?}
import org.polyfrost.polyplus.client.cosmetics.access.PlayerEmotesAccess

object EmoteApi {
    fun stop(player: AbstractClientPlayer) {
        org.polyfrost.polyplus.client.titans.TitansEmotes.stop()
        (player as PlayerEmotesAccess).`polyplus$emoteController`().stop()
    }

    fun playOwnedEmote(player: AbstractClientPlayer, emoteId: Int): Boolean {
        org.polyfrost.polyplus.client.titans.TitansEmotes.id(emoteId)?.let { return org.polyfrost.polyplus.client.titans.TitansEmotes.play(it) }
        return false
    }
}
