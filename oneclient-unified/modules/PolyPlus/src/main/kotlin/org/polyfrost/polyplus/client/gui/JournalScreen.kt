@file:OptIn(org.polyfrost.oneconfig.api.ui.v1.ExperimentalOneConfigUiApi::class)
package org.polyfrost.polyplus.client.gui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.polyfrost.polyplus.client.features.ClientJournal
import org.polyfrost.polyplus.client.features.ServerProfiles
import org.polyfrost.polyplus.client.features.Waypoints
import org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig as Options
import org.polyfrost.oneconfig.api.config.v1.ConfigManager
import org.polyfrost.oneconfig.api.ui.v1.theme.OneConfigTheme
import org.polyfrost.polyplus.client.gui.wardrobe.TitansButton
import org.polyfrost.polyplus.client.gui.wardrobe.WardrobeTextField

@Composable
internal fun JournalScreen() {
    var revision by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); revision++ } }
    val scope = remember(revision) { ClientJournal.scope }
    val pings = remember(revision) { ClientJournal.pingHistory() }
    val pingColor = OneConfigTheme.accent
    var note by remember(scope) { mutableStateOf(ClientJournal.note(scope)) }
    var status by remember(scope) { mutableStateOf("") }
    var pointName by remember(scope) { mutableStateOf("") }
    var waypointRevision by remember { mutableIntStateOf(0) }
    val points = remember(scope, revision, waypointRevision) { Waypoints.points() }
    val profiles = remember(scope, revision) { ConfigManager.profiles() }
    var profile by remember(scope) { mutableStateOf(ServerProfiles.binding()?.profile ?: ConfigManager.activeProfile()) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SocialText("Session & server notebook", fontSize = 22.sp)
        if (pings.size > 1) Canvas(Modifier.fillMaxWidth().height(64.dp)) {
            val ceiling = maxOf(100, pings.maxOrNull() ?: 100).toFloat()
            for (index in 1 until pings.size) {
                fun point(i: Int) = Offset(i.toFloat() / (pings.size - 1) * size.width, size.height * (1f - pings[i] / ceiling))
                drawLine(pingColor, point(index - 1), point(index), strokeWidth = 1.5f)
            }
        }
        SocialText("In-world time: ${ClientJournal.sessionSeconds / 60} min ${ClientJournal.sessionSeconds % 60} s · Deaths: ${ClientJournal.deaths} · Distance: ${ClientJournal.distance.toLong()} blocks", fontSize = 12.sp)
        SocialText("The distance counter ignores jumps of 32 blocks or more. Statistics reset on reconnect.", fontSize = 11.sp)
        SocialText(if (pings.isEmpty()) "Ping: unavailable in this session" else "Ping: ${pings.last()} ms · Last ${pings.size} samples: min ${pings.min()} / average ${pings.average().toInt()} / max ${pings.max()} ms", fontSize = 12.sp)
        SocialText(pings.takeLast(30).joinToString(" · "), fontSize = 10.sp)
        SocialText(if (scope.isEmpty()) "Join a multiplayer server to use its notebook" else "Local note for the current server and account", fontSize = 14.sp)
        WardrobeTextField(note, { note = it }, "Coordinates, tasks and reminders", Modifier.fillMaxWidth().heightIn(min = 80.dp, max = 180.dp), maxLength = 4000, singleLine = false)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TitansButton("Save note") { status = runCatching { ClientJournal.saveNote(scope, note); "Note saved on this computer" }.getOrElse { it.message ?: "Could not save" } }
            TitansButton("Clear note") { note = "" }
        }
        SocialText(status, fontSize = 12.sp)
        SocialText("Automatic server preset", fontSize = 15.sp)
        SocialText("Save the current outfit and resource packs with a settings profile. They are applied on the next join; disconnecting restores the previous selection.", fontSize = 11.sp)
        for (name in profiles) TitansButton(name.ifEmpty { "Default settings" }, profile == name) { profile = name }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TitansButton("Save current look & packs") { status = runCatching { ServerProfiles.capture(profile); ServerProfiles.status }.getOrElse { it.message ?: "Could not save preset" } }
            TitansButton("Remove preset") { runCatching { ServerProfiles.remove() }; status = ServerProfiles.status }
        }
        SocialText(ServerProfiles.status, fontSize = 11.sp)
        SocialText("Local waypoints", fontSize = 15.sp)
        SocialText("Waypoints stay on this computer and are separated by account, server and dimension. Up to 32 per server; the HUD shows the five nearest visible points in this dimension.", fontSize = 11.sp)
        WardrobeTextField(pointName, { pointName = it }, "Waypoint name", Modifier.fillMaxWidth(), maxLength = 32)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TitansButton("Save current position") { status = runCatching { Waypoints.addHere(pointName); waypointRevision++; pointName = ""; Waypoints.status }.getOrElse { it.message ?: "Could not save waypoint" } }
            TitansButton(if (Options.waypointsHud) "Waypoint HUD: on" else "Waypoint HUD: off", Options.waypointsHud) { Options.waypointsHud = !Options.waypointsHud; Options.save(); Waypoints.tick(); waypointRevision++ }
        }
        points.forEach { point -> key(point.id()) {
            SocialText("${point.label()} · ${point.x()}, ${point.y()}, ${point.z()} · ${point.dimension().substringAfter(':')}${Waypoints.distance(point)?.let { " · ${it}m" }.orEmpty()}", fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TitansButton(if (point.visible()) "Hide waypoint" else "Show waypoint") { runCatching { Waypoints.visible(scope,point.id(),!point.visible()); waypointRevision++ }.onFailure { status = it.message.orEmpty() } }
                TitansButton("Remove waypoint") { runCatching { Waypoints.remove(scope,point.id()); waypointRevision++ }.onFailure { status = it.message.orEmpty() } }
            }
        } }
        SocialText(Waypoints.status, fontSize = 11.sp)
    }
}
