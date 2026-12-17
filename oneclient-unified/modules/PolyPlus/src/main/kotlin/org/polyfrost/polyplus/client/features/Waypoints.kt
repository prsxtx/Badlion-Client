package org.polyfrost.polyplus.client.features

import net.minecraft.client.Minecraft
import org.badlion.client.waypoints.LocalWaypoints
import org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig as Options
import kotlin.math.*

/** Points are scoped to this account and multiplayer server; another dimension never shows a HUD marker. */
object Waypoints {
    private var source = ""
    private var saved = LocalWaypoints.empty()
    private var valid = true
    var status = "Stored on this computer only"; private set
    private var lines = emptyList<String>()
    fun lines(): List<String> = lines
    private fun load() {
        if (source == Options.localWaypoints) return
        source = Options.localWaypoints
        runCatching { LocalWaypoints.parse(source) }.fold({ saved = it; valid = true }, {
            saved = LocalWaypoints.empty(); valid = false; status = "Could not read waypoints; the saved data was kept"
        })
    }
    private fun save(value: LocalWaypoints) {
        check(valid) { "Repair the saved waypoint data before editing" }
        saved = value; Options.localWaypoints = value.serialize(); source = Options.localWaypoints; Options.save()
        tick()
    }
    fun points(): List<LocalWaypoints.Point> { load(); return saved.points(ClientJournal.scope) }
    fun dimension(): String? {
        val mc = Minecraft.getInstance()
        //? if >1.8.9 {
        return mc.level?.dimension()?.let {
            //? if >=1.21.11 {
            it.identifier().toString()
            //?} else {
            //it.location().toString()
            //?}
        }
        //?} else {
        /*return mc.player?.let { when (it.dimension) { -1 -> "minecraft:the_nether"; 0 -> "minecraft:overworld"; 1 -> "minecraft:the_end"; else -> null } }
        *///?}
    }
    fun addHere(name: String) {
        load(); check(valid) { status }
        val player = Minecraft.getInstance().player ?: error("Join a multiplayer server first")
        val dimension = dimension() ?: error("Unknown dimension")
        check(ClientJournal.scope.isNotEmpty()) { "Join a multiplayer server first" }
        save(saved.add(ClientJournal.scope, dimension, name, floor(player.x).toInt(), floor(player.y).toInt(), floor(player.z).toInt()))
        status = "Waypoint saved locally"
    }
    fun remove(scope: String, id: String) { load(); check(scope == ClientJournal.scope && scope.isNotEmpty()); save(saved.remove(scope,id)); status = "Waypoint removed" }
    fun visible(scope: String, id: String, visible: Boolean) { load(); check(scope == ClientJournal.scope && scope.isNotEmpty()); save(saved.visible(scope,id,visible)) }
    fun distance(point: LocalWaypoints.Point): Long? {
        val player = Minecraft.getInstance().player ?: return null
        if (point.scope() != ClientJournal.scope || point.dimension() != dimension()) return null
        return sqrt((point.x() - player.x).pow(2) + (point.y() - player.y).pow(2) + (point.z() - player.z).pow(2)).roundToLong()
    }
    fun tick() {
        load()
        val player = Minecraft.getInstance().player
        val dimension = dimension()
        lines = if (!Options.waypointsHud || player == null || ClientJournal.scope.isEmpty()) emptyList() else
            saved.points(ClientJournal.scope).filter { it.visible() && it.dimension() == dimension }
                .sortedBy { (it.x() - player.x).pow(2) + (it.y() - player.y).pow(2) + (it.z() - player.z).pow(2) }.take(5).map {
                    val dx = it.x() - player.x; val dz = it.z() - player.z
                    val bearing = ((atan2(dx, -dz) * 180 / PI + 360 + 22.5) / 45).toInt() % 8
                    "${it.label()} · ${distance(it)}m ${listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")[bearing]}"
                }
    }
}
