package org.polyfrost.polyplus.client.titans

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import net.minecraft.client.Minecraft
import org.badlion.titans.SocialState
import org.badlion.titans.TitansApi
import org.polyfrost.polyplus.client.utils.ClientPlatform
import java.util.UUID

/** Friend requests and explicitly shared workspaces on the existing authenticated service actor. */
object TitansSocial {
    private var owner: UUID? = null
    private var received = 0L
    private var serverTime = 0L
    private var nextHeartbeat = 0L
    var busy = false
        private set
    var status = "Refresh to load Titans friends"
        private set
    private var value: SocialState? = null
    fun state(): SocialState? = value.takeIf { owner == ClientPlatform.localPlayerUuid() }
    fun fresh(): Boolean = state() != null && System.nanoTime() - received < 45_000_000_000L
    fun now(): Long = serverTime + ((System.nanoTime() - received).coerceAtLeast(0) / 1_000_000)
    fun reset() { owner = null; value = null; busy = false; received = 0; nextHeartbeat = 0; status = "Refresh to load Titans friends" }
    fun action(name: String): JsonObject = JsonObject().apply { addProperty("action", name) }

    fun tick() {
        // Presence is sent only after the server has confirmed this account's saved opt-in.
        if (!busy && state()?.visible() == true && System.nanoTime() >= nextHeartbeat) refresh()
    }

    fun refresh() = perform { service ->
        val social = service.friends()
        if (social.get("visible").asBoolean) service.friendAction("PUT", "v1/friends/presence", JsonObject().apply { addProperty("visible", true) })
        snapshot(service, social)
    }

    fun presence(enabled: Boolean) = perform { service ->
        service.friendAction("PUT", "v1/friends/presence", JsonObject().apply { addProperty("visible", enabled) })
        snapshot(service)
    }

    fun request(name: String) {
        if (!name.matches(Regex("[A-Za-z0-9_]{1,16}"))) { status = "Enter a Minecraft username"; return }
        friend("POST", "request", JsonObject().apply { addProperty("name", name) })
    }
    fun respond(id: UUID, accept: Boolean) = friend("POST", "respond", JsonObject().apply { addProperty("uuid", id.toString()); addProperty("accept", accept) })
    fun remove(id: UUID, block: Boolean = false) = friend(if (block) "POST" else "DELETE", if (block) "block" else "link", JsonObject().apply { addProperty("uuid", id.toString()) })
    private fun friend(method: String, route: String, body: JsonObject) = perform { service -> service.friendAction(method, "v1/friends/$route", body); snapshot(service) }

    fun createParty(name: String) = community(action("createParty").apply { addProperty("name", name) })
    fun respondInvite(party: SocialState.Party, accept: Boolean) = community(partyAction("respondInvite", party).apply { addProperty("accept", accept) })
    fun leave(party: SocialState.Party) = community(partyAction("leaveParty", party))
    fun invite(party: SocialState.Party, friend: UUID) = community(partyAction("invite", party).apply { addProperty("member", friend.toString()) })
    private fun partyAction(name: String, party: SocialState.Party) = action(name).apply { addProperty("party", party.id()); addProperty("revision", party.revision()) }
    private fun community(body: JsonObject) = perform { service -> service.community(body); snapshot(service) }

    fun materials(party: SocialState.Party, rows: List<SocialState.Material>) {
        require(rows.size <= 32)
        val values = JsonArray()
        for (row in rows) values.add(JsonObject().apply { addProperty("item", row.item()); addProperty("count", row.count()); addProperty("done", row.done()); SocialState.material(this) })
        community(partyAction("materials", party).apply { add("materials", values) })
    }

    fun sharePosition(party: SocialState.Party, name: String) {
        val mc = Minecraft.getInstance()
        val player = mc.player ?: run { status = "Join a world first"; return }
        // A multiplayer scope matches Titans' SHA-256 server namespace; no address is sent.
        //? if > 1.8.9 {
        if (mc.singleplayerServer != null) { status = "Join a multiplayer world to share your position"; return }
        val server = mc.currentServer?.ip
        val dimension = mc.level?.dimension()?.let {
            //? if >=1.21.11 {
            it.identifier().toString()
            //?} else {
            //it.location().toString()
            //?}
        }
        val x = player.blockX; val y = player.blockY; val z = player.blockZ
        //?} else {
        /*if (mc.server != null) { status = "Join a multiplayer world to share your position"; return }
        val server = mc.currentServerEntry?.ip
        val dimension = when (player.dimension) { -1 -> "minecraft:the_nether"; 0 -> "minecraft:overworld"; 1 -> "minecraft:the_end"; else -> null }
        val x = kotlin.math.floor(player.x).toInt(); val y = kotlin.math.floor(player.y).toInt(); val z = kotlin.math.floor(player.z).toInt()
        *///?}
        if (server == null || dimension == null) { status = "Join a multiplayer world first"; return }
        val hash = java.security.MessageDigest.getInstance("SHA-256").digest(("server:" + server.trim().lowercase(java.util.Locale.ROOT)).toByteArray(Charsets.UTF_8))
        val world = hash.joinToString("") { "%02x".format(it.toInt() and 255) }
        val point = JsonObject().apply { addProperty("world", world); addProperty("dimension", dimension); addProperty("x", x); addProperty("y", y); addProperty("z", z); addProperty("name", name) }
        try { SocialState.point(point) } catch (_: Exception) { status = "Enter a waypoint name (1–48 characters)"; return }
        community(partyAction("sharePoint", party).apply { add("point", point) })
    }

    private fun snapshot(service: TitansApi, friends: JsonObject? = null): JsonObject = JsonObject().apply {
        add("friends", friends ?: service.friends()); add("parties", service.community(action("parties")))
    }

    private fun perform(request: (TitansApi) -> JsonObject) {
        if (busy) return
        val account = ClientPlatform.localPlayerUuid()
        busy = true; status = "Connecting…"; nextHeartbeat = System.nanoTime() + 30_000_000_000L
        TitansService.submit(request) { result ->
            if (ClientPlatform.localPlayerUuid() != account) return@submit
            busy = false
            result.fold(onSuccess = { body ->
                try {
                    val parsed = SocialState.parse(body.getAsJsonObject("friends"), body.getAsJsonObject("parties"), account)
                    owner = account; value = parsed; received = System.nanoTime()
                    serverTime = TitansService.confirmed?.serverNow() ?: System.currentTimeMillis()
                    status = "Up to date"
                } catch (_: Exception) { status = "Invalid friend/workspace response" }
            }, onFailure = { error ->
                status = when ((error as? TitansApi.Failure)?.status()) {
                    401 -> "Minecraft verification failed"
                    403 -> "This action is not permitted"
                    404 -> "Player or group unavailable"
                    409 -> "Changed elsewhere or limit reached · refresh first"
                    422, 400 -> "Check the entered values"
                    429 -> "Too many changes · retry in a minute"
                    null -> if (error is IllegalStateException) error.message ?: "Not connected" else "Friend service unavailable"
                    else -> "Friend service unavailable"
                }
            })
        }
    }
}
