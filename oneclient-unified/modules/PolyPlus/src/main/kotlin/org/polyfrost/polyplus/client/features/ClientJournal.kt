package org.polyfrost.polyplus.client.features

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.minecraft.client.Minecraft
import org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig as Options
import org.polyfrost.polyplus.client.utils.ClientPlatform
import java.security.MessageDigest
import java.util.HexFormat

/** Local session statistics; no packet injection, network probing or account credentials. */
object ClientJournal {
    var scope = ""; private set
    var sessionSeconds = 0L; private set
    var deaths = 0; private set
    var distance = 0.0; private set
    private var connection: Any? = null
    private var owner: java.util.UUID? = null
    private var started = 0L
    private var nextPing = 0L
    private var previous: DoubleArray? = null
    private var alive = true
    private val pings = ArrayDeque<Int>()
    fun pingHistory(): List<Int> = pings.toList()
    fun tick() {
        val mc = Minecraft.getInstance()
        val player = mc.player
        //? if > 1.8.9 {
        val link = mc.connection
        val address = mc.currentServer?.ip
        //?} else {
        /*val link = mc.networkHandler
        val address = mc.currentServerEntry?.ip
        *///?}
        val id = player?.uuid
        if (link !== connection || owner != id) {
            connection = link; owner = id; started = System.nanoTime()
            sessionSeconds = 0; deaths = 0; distance = 0.0; previous = null; alive = true; pings.clear(); nextPing = 0L
            scope = if (address != null && id != null) id.toString() + ":" + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(address.trim().lowercase(java.util.Locale.ROOT).toByteArray())) else ""
        }
        if (player == null) { previous = null; return }
        val now = System.nanoTime()
        sessionSeconds = (now - started).coerceAtLeast(0) / 1_000_000_000L
        val position = doubleArrayOf(player.x, player.y, player.z)
        previous?.let { before ->
            val step = kotlin.math.sqrt(position.indices.sumOf { (position[it] - before[it]).let { v -> v * v } })
            if (step < 32) distance += step
        }
        previous = position
        if (alive && !player.isAlive) deaths++
        alive = player.isAlive
        if (scope.isNotEmpty() && now >= nextPing) {
            nextPing = now + 1_000_000_000L
            //? if > 1.8.9 {
            val ping = link?.getPlayerInfo(player.uuid)?.latency
            //?} else {
            /*val ping = link?.getOnlinePlayer(player.uuid)?.ping
            *///?}
            if (ping != null && ping in 0..60_000) { pings.addLast(ping); while (pings.size > 300) pings.removeFirst() }
        }
    }
    fun note(key: String): String = runCatching { JsonParser.parseString(Options.serverNotes).asJsonObject.get(key)?.asString.orEmpty() }.getOrDefault("")
    fun saveNote(key: String, note: String) {
        require(key == scope && key.isNotEmpty() && note.length <= 4000) { "Join the same server to save this note" }
        val notes = runCatching { JsonParser.parseString(Options.serverNotes).asJsonObject }.getOrElse { JsonObject() }
        if (!notes.has(key)) require(notes.size() < 128) { "The local notebook holds at most 128 servers" }
        if (note.isBlank()) notes.remove(key) else notes.addProperty(key, note)
        Options.serverNotes = notes.toString(); Options.save()
    }
}
