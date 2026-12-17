@file:OptIn(org.polyfrost.oneconfig.api.ui.v1.ExperimentalOneConfigUiApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package org.polyfrost.polyplus.client.gui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.JsonParser
import kotlinx.coroutines.delay
import org.badlion.titans.SocialState
import org.polyfrost.oneconfig.utils.v1.ClipboardHelper
import org.polyfrost.polyplus.client.titans.TitansSocial
import org.polyfrost.polyplus.client.utils.ClientPlatform

/** Service provider within the existing Social window, sharing its controls and theme. */
@Composable
internal fun TitansSocialPanel() {
    val account = ClientPlatform.localPlayerUuid()
    var state by remember(account) { mutableStateOf(TitansSocial.state()) }
    var status by remember(account) { mutableStateOf(TitansSocial.status) }
    var busy by remember(account) { mutableStateOf(TitansSocial.busy) }
    var fresh by remember(account) { mutableStateOf(TitansSocial.fresh()) }
    var now by remember(account) { mutableLongStateOf(TitansSocial.now()) }
    var friendName by remember(account) { mutableStateOf("") }
    var groupName by remember(account) { mutableStateOf("") }
    var selected by remember(account) { mutableStateOf<String?>(null) }
    var confirmation by remember(account) { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    var pointName by remember(account) { mutableStateOf("Shared waypoint") }
    var materialPreview by remember(account) { mutableStateOf<List<SocialState.Material>?>(null) }
    var importMessage by remember(account) { mutableStateOf<String?>(null) }
    LaunchedEffect(account) {
        var nextRefresh = 0L
        while (true) {
            if (System.nanoTime() >= nextRefresh && !TitansSocial.busy) {
                TitansSocial.refresh(); nextRefresh = System.nanoTime() + 15_000_000_000L
            }
            state = TitansSocial.state(); status = TitansSocial.status; busy = TitansSocial.busy
            fresh = TitansSocial.fresh(); now = TitansSocial.now(); delay(500)
        }
    }
    val active = state
    val party = active?.parties()?.firstOrNull { it.id() == selected && it.expiresAt() > now }
    LaunchedEffect(selected) { materialPreview = null; importMessage = null }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SocialText("Titans friends & groups", fontSize = 18.sp)
        SocialText("$status${if (active != null && !fresh) " · cached list, refresh required" else ""}", fontSize = 12.sp, color = SocialTextSecondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            SocialButton("Refresh", enabled = !busy) { TitansSocial.refresh() }
            SocialButton(if (active?.visible() == true) "Go offline" else "Share online status", enabled = !busy && fresh) {
                TitansSocial.presence(active?.visible() != true)
            }
        }
        SocialText("Only accepted friends can see your optional online status. Groups never share your live position.", fontSize = 12.sp, color = SocialTextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            SocialTextField(friendName, { friendName = it }, Modifier.weight(1f), placeholder = "Minecraft username", maxLength = 16)
            SocialButton("Add friend", enabled = !busy) { TitansSocial.request(friendName) }
        }
        active?.incoming()?.forEach { person ->
            SocialText("Request from ${person.name()}", fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                SocialButton("Accept", enabled = !busy && fresh) { TitansSocial.respond(person.uuid(), true) }
                SocialButton("Decline", enabled = !busy && fresh) { TitansSocial.respond(person.uuid(), false) }
            }
        }
        active?.outgoing()?.forEach { person -> SocialText("Pending: ${person.name()}", fontSize = 12.sp, color = SocialTextSecondary) }
        SocialText("Friends (${active?.friends()?.size ?: 0})", fontSize = 16.sp)
        active?.friends()?.forEach { person ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SocialAvatar(person.uuid().toString(), 30.dp)
                SocialText("${person.name()} · ${if (fresh && person.online()) "Online" else "Offline"}", fontSize = 14.sp, modifier = Modifier.weight(1f))
                SocialButton("Remove", enabled = !busy && fresh) { confirmation = "Remove ${person.name()} from Titans friends?" to { TitansSocial.remove(person.uuid()) } }
                SocialButton("Block", enabled = !busy && fresh) { confirmation = "Block ${person.name()} on Titans?" to { TitansSocial.remove(person.uuid(), true) } }
            }
        }
        SocialText("Temporary groups · expire after 24 hours", fontSize = 16.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            SocialTextField(groupName, { groupName = it }, Modifier.weight(1f), placeholder = "Group name", maxLength = 32)
            SocialButton("Create group", enabled = !busy && groupName.isNotBlank()) { TitansSocial.createParty(groupName) }
        }
        active?.parties()?.filter { it.expiresAt() > now }?.forEach { entry ->
            if (entry.invited()) {
                SocialText("Invitation: ${entry.name()}", fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    SocialButton("Join", enabled = !busy && fresh) { TitansSocial.respondInvite(entry, true) }
                    SocialButton("Decline", enabled = !busy && fresh) { TitansSocial.respondInvite(entry, false) }
                }
            } else SocialButton(entry.name(), filled = entry.id() == selected, enabled = !busy) { selected = entry.id() }
        }
        if (party != null && !party.invited()) {
            SocialText(party.name(), fontSize = 16.sp)
            SocialText("Members: ${party.members().values.joinToString()} · ${party.invites().size} pending invites", fontSize = 12.sp, color = SocialTextSecondary)
            SocialButton(if (party.leader() == account) "Close group" else "Leave group", enabled = !busy && fresh) {
                confirmation = "${if (party.leader() == account) "Close" else "Leave"} ${party.name()}?" to { TitansSocial.leave(party); selected = null }
            }
            if (party.leader() == account) {
                SocialText("Invite an accepted friend", fontSize = 12.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    active?.friends()?.filter { !party.members().containsKey(it.uuid()) && it.uuid() !in party.invites() }?.forEach { friend ->
                        SocialButton(friend.name(), enabled = !busy && fresh) { confirmation = "Invite ${friend.name()} to ${party.name()}?" to { TitansSocial.invite(party, friend.uuid()) } }
                    }
                }
            }
            SocialText("Shared waypoints", fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                SocialTextField(pointName, { pointName = it }, Modifier.weight(1f), placeholder = "Waypoint name", maxLength = 48)
                SocialButton("Share position", enabled = !busy && fresh) {
                    confirmation = "Share your current block coordinates with members of ${party.name()}?" to { TitansSocial.sharePosition(party, pointName) }
                }
            }
            party.points().forEach { point -> SocialText("${point.name()}: ${point.x()}, ${point.y()}, ${point.z()} · ${point.dimension().substringAfter(':')} · ${point.by()}", fontSize = 12.sp) }
            SocialText("Shared materials", fontSize = 14.sp)
            party.materials().forEachIndexed { index, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    SocialText("${row.item().substringAfter(':')}: ${row.done()} / ${row.count()}", fontSize = 12.sp, modifier = Modifier.weight(1f))
                    SocialButton("+1", enabled = !busy && fresh && row.done() < row.count()) {
                        val rows = party.materials().toMutableList(); rows[index] = SocialState.Material(row.item(), row.count(), row.done() + 1)
                        TitansSocial.materials(party, rows)
                    }
                }
            }
            SocialButton("Preview material JSON from clipboard", enabled = !busy) {
                try {
                    val text = requireNotNull(ClipboardHelper.getString()); require(text.toByteArray(Charsets.UTF_8).size <= 16_384)
                    val array = JsonParser().parse(text).asJsonArray; require(array.size() <= 32)
                    materialPreview = array.map { SocialState.material(it.asJsonObject) }; importMessage = "Preview only · use Share materials to publish"
                } catch (_: Exception) { materialPreview = null; importMessage = "Invalid material list. Expected item, count and done rows (max 32)." }
            }
            importMessage?.let { SocialText(it, fontSize = 12.sp, color = SocialTextSecondary) }
            materialPreview?.let { rows ->
                rows.forEach { SocialText("${it.item()}: ${it.done()} / ${it.count()}", fontSize = 12.sp) }
                SocialButton("Share materials", enabled = !busy && fresh) {
                    confirmation = "Replace ${party.name()}'s shared material list with these ${rows.size} rows?" to { TitansSocial.materials(party, rows); materialPreview = null }
                }
            }
        }
        confirmation?.let { prompt ->
            SocialText(prompt.first, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                SocialButton("Confirm", enabled = !busy && fresh, filled = true) { confirmation = null; prompt.second() }
                SocialButton("Cancel") { confirmation = null }
            }
        }
    }
}
