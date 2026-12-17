package org.polyfrost.polyplus.client.features

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import net.minecraft.client.Minecraft
import org.oneclient.unified.runtime.UnifiedPlatform
import org.polyfrost.oneconfig.api.config.v1.ConfigManager
import org.polyfrost.polyplus.client.PolyPlusClient
import org.polyfrost.polyplus.client.titans.TitansService
import org.polyfrost.polyplus.client.utils.ClientPlatform
import org.badlion.titans.cosmetics.Selection
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/** Local, account-scoped server presets. A disconnect restores the previous profile and resource packs. */
object ServerProfiles {
    data class Binding(val profile: String, val look: Selection, val packs: List<String>)
    private data class Baseline(val owner: UUID, val profile: String, val look: Selection, val packs: List<String>)
    private val lock = Mutex()
    private val file get() = UnifiedPlatform.loader().gameDir.resolve("badlion/server-profiles.json")
    private var bindings = emptyMap<String, Binding>()
    private var baseline: Baseline? = null
    private var current = ""
    private var attempted = ""
    private var initialized = false
    var status = "Loading server profiles…"; private set
    private var ready = false
    private var revision = 0L
    private var written = 0L
    fun initialize() {
        if (initialized) return
        initialized = true
        PolyPlusClient.SCOPE.launch(Dispatchers.IO) {
            val parsed = runCatching {
                if (!Files.exists(file)) return@runCatching emptyMap<String, Binding>()
                require(Files.size(file) < 2_000_000) { "Server preset file exceeds size limit" }
                val json = JsonParser.parseString(Files.readString(file)).asJsonObject
                require(json.get("format").asInt == 1)
                val entries = json.getAsJsonObject("bindings"); require(entries.size() <= 128)
                entries.entrySet().associate { (scope, value) ->
                    require(scope.matches(Regex("[a-f0-9-]{36}:[a-f0-9]{64}")))
                    val entry = value.asJsonObject
                    val profile = entry.get("profile").asString; require(profile.length <= 128)
                    val packs = entry.getAsJsonArray("packs").map { it.asString }; require(packs.size <= 256 && packs.all { it.length <= 512 })
                    scope to Binding(profile, Selection.parse(entry.get("look").asString), packs)
                }
            }
            ClientPlatform.runOnMain {
                parsed.fold({ bindings = it; ready = true; status = "Server presets are stored on this computer" }, { status = "Could not read server presets; the original file was kept" })
            }
        }
    }
    fun binding() = bindings[ClientJournal.scope]
    fun capture(profile: String) {
        check(ready && ClientJournal.scope.isNotEmpty()) { "Join a multiplayer server first" }
        require(profile in ConfigManager.profiles()) { "Choose an existing settings profile" }
        require(bindings.size < 128 || bindings.containsKey(ClientJournal.scope)) { "Server preset limit reached" }
        bindings = bindings + (ClientJournal.scope to Binding(profile, TitansService.selection(), selectedPacks()))
        persist(); status = "Saved current outfit and resource packs for this server"
    }
    fun remove() { check(ready); bindings = bindings - ClientJournal.scope; persist(); status = "Automatic preset removed" }
    private fun persist() {
        val snapshot = bindings
        val ticket = ++revision
        PolyPlusClient.SCOPE.launch(Dispatchers.IO) { lock.withLock {
            if (ticket < written) return@withLock
            runCatching {
                val entries = JsonObject()
                for ((scope, binding) in snapshot) entries.add(scope, JsonObject().apply {
                    addProperty("profile", binding.profile); addProperty("look", binding.look.toString())
                    add("packs", JsonArray().apply { binding.packs.forEach(::add) })
                })
                Files.createDirectories(file.parent)
                val temporary = file.resolveSibling(file.fileName.toString() + ".tmp")
                Files.writeString(temporary, JsonObject().apply { addProperty("format", 1); add("bindings", entries) }.toString())
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING)
                written = ticket
            }.onFailure { ClientPlatform.runOnMain { status = "Could not save server preset" } }
        } }
    }
    fun tick() {
        initialize()
        if (!ready) return
        val scope = ClientJournal.scope
        if (scope != current) {
            baseline?.let { previous ->
                runCatching {
                    if (ClientPlatform.localPlayerUuid() == previous.owner) {
                        if (ConfigManager.activeProfile() != previous.profile) ConfigManager.openProfile(previous.profile)
                        TitansService.equip(previous.look); applyPacks(previous.packs)
                    }
                }.onFailure { status = "Could not restore the previous preset" }
            }
            baseline = null; current = scope; attempted = ""
        }
        if (scope.isEmpty() || attempted == scope) return
        attempted = scope
        val binding = bindings[scope] ?: return
        runCatching {
            check(binding.profile in ConfigManager.profiles()) { "Saved settings profile is missing" }
            baseline = Baseline(ClientPlatform.localPlayerUuid(), ConfigManager.activeProfile(), TitansService.selection(), selectedPacks())
            ConfigManager.openProfile(binding.profile)
            TitansService.equip(binding.look); applyPacks(binding.packs)
            status = "Server preset applied"
        }.onFailure { status = it.message ?: "Could not apply server preset" }
    }
    private fun selectedPacks(): List<String> {
        val mc = Minecraft.getInstance()
        //? if > 1.8.9 {
        return mc.resourcePackRepository.selectedIds.toList()
        //?} else {
        /*return mc.resourcePacks.selectedPacks.map { it.name }
        *///?}
    }
    private fun applyPacks(ids: List<String>) {
        if (selectedPacks() == ids) return
        val mc = Minecraft.getInstance()
        //? if > 1.8.9 {
        val repository = mc.resourcePackRepository
        repository.setSelected(ids.filter { repository.getPack(it) != null })
        mc.options.resourcePacks.clear(); mc.options.resourcePacks.addAll(repository.selectedIds); mc.options.save()
        mc.reloadResourcePacks()
        //?} else {
        /*val repository = mc.resourcePacks
        repository.setSelectedPacks(ids.mapNotNull { name -> repository.availablePacks.firstOrNull { it.name == name } })
        mc.options.resourcePacks.clear(); mc.options.resourcePacks.addAll(repository.selectedPacks.map { it.name }); mc.options.save()
        mc.reloadResources()
        *///?}
    }
}
