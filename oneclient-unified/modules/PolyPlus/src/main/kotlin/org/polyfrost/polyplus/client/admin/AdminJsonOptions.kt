package org.polyfrost.polyplus.client.admin

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.badlion.client.AdminFeatures
import org.polyfrost.polyplus.client.PolyPlusConfig

/** Bounded, validated snapshots; persisted settings never confer authority or turn a module on. */
class AdminJsonOptions<T : Any>(private val type: Class<T>, private val factory: () -> T,
    private val validate: (T) -> Unit, private val read: () -> String, private val write: (String) -> Unit) {
    private val gson = Gson()
    private var encoded: String? = null
    private var current = factory()

    fun snapshot(): T {
        val value = read()
        if (encoded != value) {
            current = runCatching {
                require(value.length <= 65536)
                val defaults = gson.toJsonTree(factory()).asJsonObject
                merge(defaults, JsonParser().parse(value).asJsonObject)
                gson.fromJson(defaults, type).also(validate)
            }.getOrElse { factory() }
            encoded = value
        }
        return current
    }

    fun draft(): T = gson.fromJson(gson.toJson(snapshot()), type)
    fun save(value: T): Boolean {
        if (!AdminFeatures.enabled()) return false
        validate(value)
        write(gson.toJson(value))
        encoded = null
        PolyPlusConfig.save()
        return true
    }

    private fun merge(defaults: JsonObject, values: JsonObject) {
        values.entrySet().forEach { (key, value) ->
            require(defaults.has(key) && !value.isJsonNull) { "Unknown or null option: $key" }
            val previous = defaults.get(key)
            if (previous.isJsonObject) merge(previous.asJsonObject, value.asJsonObject)
            else defaults.add(key, value)
        }
    }
}
