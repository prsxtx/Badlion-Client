package org.polyfrost.polyplus.client

import net.minecraft.client.Minecraft
//? if > 1.8.9 {
import net.minecraft.client.multiplayer.ServerData
import net.minecraft.client.multiplayer.ServerList
//?} else {
/*import net.minecraft.client.options.ServerListEntry as ServerData
import net.minecraft.client.options.ServerList
*///?}
import java.io.File
import kotlinx.serialization.Serializable

@Serializable
data class RecentServer(val name: String, val ip: String, val lastPlayed: Long = 0L)

object PolyPlusRecentServers {
    private const val MAX = 3
    private const val MAX_PINNED = 2

    @Serializable
    private data class State(
        val recents: List<RecentServer> = emptyList(),
        val lastDirect: RecentServer? = null,
        val pinned: List<RecentServer> = emptyList(),
    )

    //? if > 1.8.9 {
    private val file: File by lazy { File(Minecraft.getInstance().gameDirectory, "polyplus/recent_servers.json") }
    //?} else {
    /*private val file: File by lazy { File(Minecraft.getInstance().gameDir, "polyplus/recent_servers.json") }
    *///?}
    private val recents = mutableListOf<RecentServer>()
    private val pinned = mutableListOf<RecentServer>()
    private var lastDirect: RecentServer? = null
    private var loaded = false
    private var cachedDisplayServers: List<ServerData>? = null

    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        runCatching {
            if (file.exists()) {
                val state = PolyPlusClient.JSON.decodeFromString(State.serializer(), file.readText())
                recents.clear()
                recents.addAll(state.recents)
                lastDirect = state.lastDirect
                pinned.addAll(state.pinned.distinctBy { it.ip.lowercase() }.take(MAX_PINNED))
            }
        }
    }

    private fun persist(): Boolean =
        runCatching {
            file.parentFile?.mkdirs()
            val state = State(recents.toList(), lastDirect, pinned.toList())
            val temporary = java.nio.file.Files.createTempFile(file.toPath().parent, "recent-servers-", ".tmp")
            try {
                java.nio.file.Files.writeString(temporary, PolyPlusClient.JSON.encodeToString(State.serializer(), state))
                try {
                    java.nio.file.Files.move(temporary, file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
                } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                    java.nio.file.Files.move(temporary, file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
                }
            } finally {
                java.nio.file.Files.deleteIfExists(temporary)
            }
        }.isSuccess

    @Synchronized
    fun pinnedAddresses(): Set<String> {
        ensureLoaded()
        return pinned.mapTo(HashSet()) { it.ip.lowercase() }
    }

    @Synchronized
    fun togglePinned(server: ServerData): Boolean {
        ensureLoaded()
        val before = pinned.toList()
        if (!pinned.removeAll { it.ip.equals(server.ip, ignoreCase = true) }) {
            if (pinned.size >= MAX_PINNED) return false
            pinned.add(RecentServer(server.name, server.ip))
        }
        if (!persist()) {
            pinned.clear()
            pinned.addAll(before)
            return false
        }
        cachedDisplayServers = null
        return true
    }

    @JvmStatic
    @Synchronized
    fun record(name: String?, ip: String?) {
        val address = ip?.trim().orEmpty()
        if (address.isEmpty()) return
        ensureLoaded()

        val entry = RecentServer(name?.trim().takeUnless { it.isNullOrEmpty() } ?: address, address, System.currentTimeMillis())
        recents.removeAll { it.ip.equals(address, ignoreCase = true) }
        recents.add(0, entry)
        while (recents.size > MAX) recents.removeAt(recents.lastIndex)

        if (!isSaved(address)) lastDirect = entry

        cachedDisplayServers = null
        persist()
    }

    @Synchronized
    fun displayServers(): List<ServerData> {
        cachedDisplayServers?.let { return it }

        ensureLoaded()
        val saved = runCatching { loadServerList() }.getOrNull()
        val savedByIp = HashMap<String, ServerData>()
        if (saved != null) {
            for (i in 0 until saved.size()) {
                val data = saved.get(i)
                savedByIp.putIfAbsent(data.ip.lowercase(), data)
            }
        }

        val out = LinkedHashMap<String, ServerData>()
        fun add(name: String, ip: String) {
            val key = ip.lowercase()
            if (key in out) return
            //? if > 1.8.9 {
            out[key] = savedByIp[key] ?: ServerData(name, ip, ServerData.Type.OTHER)
            //?} else {
            /*out[key] = savedByIp[key] ?: ServerData(name, ip, false)
            *///?}
        }

        pinned.forEach { add(it.name, it.ip) }
        val limit = pinned.size + MAX
        recents.forEach { add(it.name, it.ip) }
        if (saved != null) {
            var i = 0
            while (i < saved.size() && out.size < limit) {
                val data = saved.get(i)
                add(data.name, data.ip)
                i++
            }
        }
        if (out.size < limit) lastDirect?.let { add(it.name, it.ip) }

        return out.values.toList().also { cachedDisplayServers = it }
    }

    @Synchronized
    fun lastPlayed(ip: String): Long {
        ensureLoaded()
        return (recents.firstOrNull { it.ip.equals(ip, ignoreCase = true) } ?: lastDirect?.takeIf { it.ip.equals(ip, ignoreCase = true) })
            ?.lastPlayed ?: 0L
    }

    private fun isSaved(ip: String): Boolean = runCatching {
        val list = loadServerList()
        (0 until list.size()).any { list.get(it).ip.equals(ip, ignoreCase = true) }
    }.getOrDefault(false)

    private fun loadServerList(): ServerList =
        ServerList(Minecraft.getInstance()).apply { load() }
}
