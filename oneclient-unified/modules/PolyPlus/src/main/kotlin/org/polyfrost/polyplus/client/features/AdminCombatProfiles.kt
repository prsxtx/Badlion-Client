package org.polyfrost.polyplus.client.features

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.badlion.client.AdminFeatures
import org.polyfrost.oneconfig.api.notifications.v1.Notifications
import org.polyfrost.oneconfig.api.ui.v1.keybind.OneConfigKeybind
import org.polyfrost.polyplus.client.PolyPlusConfig
import org.polyfrost.polyplus.client.utils.ClientPlatform

object AdminCombatProfiles {
    private val gson = Gson()
    private val fields by lazy {
        PolyPlusConfig::class.java.declaredFields.filter {
            it.name.startsWith("localReach") || it.name.startsWith("localVelocity") ||
                it.name in setOf("localNoHitDelay", "combatStatusHud", "combatDistanceHud", "combatVelocityDiagnostic")
        }.onEach { it.isAccessible = true }
    }

    private fun library(): JsonObject {
        require(PolyPlusConfig.combatProfilesJson.length <= 262144) { "Profile storage is too large" }
        return JsonParser().parse(PolyPlusConfig.combatProfilesJson).asJsonObject
    }

    private fun name(): String = PolyPlusConfig.combatProfileName.trim().also {
        require(it.isNotEmpty() && it.length <= 32 && it.none(Char::isISOControl)) { "Enter a profile name with 1–32 characters" }
    }

    private fun action(work: () -> String) = ClientPlatform.runOnMain {
        val message = runCatching {
            require(AdminFeatures.enabled()) { "A current Admin confirmation is required" }
            work()
        }.getOrElse { it.message ?: "Profile action failed" }
        Notifications.info("Admin Combat", message)
    }

    fun save() = action {
        val key = name()
        val library = library()
        require(library.has(key) || library.entrySet().size < 32) { "A maximum of 32 profiles can be saved" }
        val values = JsonObject()
        fields.forEach { values.add(it.name, gson.toJsonTree(it.get(PolyPlusConfig))) }
        library.add(key, values)
        val encoded = library.toString()
        require(encoded.length <= 262144) { "Profile storage is too large" }
        PolyPlusConfig.combatProfilesJson = encoded
        PolyPlusConfig.save()
        "Saved $key"
    }

    private fun apply(name: String, library: JsonObject) {
        val values = library.getAsJsonObject(name) ?: error("Profile not found")
        val changes = fields.filter { values.has(it.name) }.map { field ->
            val value = gson.fromJson<Any>(values.get(field.name), field.genericType)
            require(value != null) { "Invalid ${field.name}" }
            if (value is Number) require(value.toDouble().isFinite()) { "Invalid ${field.name}" }
            field.getAnnotation(org.polyfrost.oneconfig.api.config.v1.annotations.Slider::class.java)?.let {
                require(value is Number && value.toDouble() in it.min.toDouble()..it.max.toDouble()) { "Invalid ${field.name}" }
            }
            field.getAnnotation(org.polyfrost.oneconfig.api.config.v1.annotations.Dropdown::class.java)?.let {
                require(value is Number && value.toInt() in it.options.indices) { "Invalid ${field.name}" }
            }
            if (value is OneConfigKeybind) {
                require((value.keyCodes?.size ?: 0) <= 8 && (value.mouseBtns?.size ?: 0) <= 8) { "Invalid keybind" }
            }
            field to value
        }
        require(changes.isNotEmpty()) { "Profile has no combat settings" }
        changes.forEach { (field, value) ->
            if (value is OneConfigKeybind) {
                (field.get(PolyPlusConfig) as OneConfigKeybind).mergeOverwrite(value)
            } else {
                field.set(PolyPlusConfig, value)
            }
        }
        PolyPlusConfig.combatProfileName = name
        PolyPlusConfig.refreshCombatKeybinds()
        LocalCombat.resetTransientState()
        PolyPlusConfig.save()
    }

    fun load() = action {
        val key = name()
        apply(key, library())
        "Loaded $key"
    }

    fun delete() = action {
        val key = name()
        val library = library()
        require(library.has(key)) { "Profile not found" }
        library.remove(key)
        PolyPlusConfig.combatProfilesJson = library.toString()
        PolyPlusConfig.save()
        "Deleted $key"
    }

    fun next() = action {
        val library = library()
        val names = library.entrySet().map { it.key }.sorted()
        require(names.isNotEmpty()) { "Save a combat profile first" }
        val key = names[(names.indexOf(PolyPlusConfig.combatProfileName) + 1) % names.size]
        apply(key, library)
        "Loaded $key"
    }

    fun show() = action {
        val names = library().entrySet().map { it.key }.sorted()
        if (names.isEmpty()) "No saved combat profiles" else names.joinToString(", ")
    }
}
