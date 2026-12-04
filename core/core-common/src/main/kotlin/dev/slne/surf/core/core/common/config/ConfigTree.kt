package dev.slne.surf.core.core.common.config

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * The JSON operations of the config store: addressing values by dot-separated paths and
 * resolving a feature's effective config from its defaults and its entries.
 */
object ConfigTree {
    val json = Json {
        prettyPrint = false
        isLenient = false
    }

    /** The segments of a dot-separated [path]; rejects empty segments. */
    fun segments(path: String): List<String> {
        val segments = path.split('.')
        require(path.isNotBlank() && segments.none { it.isBlank() }) { "Invalid config path '$path'" }
        return segments
    }

    /** The value at [path] below [root], or `null` when it does not exist. */
    fun get(root: JsonObject, path: String): JsonElement? {
        var current: JsonElement = root
        for (segment in segments(path)) {
            current = (current as? JsonObject)?.get(segment) ?: return null
        }
        return current
    }

    /**
     * [root] with [value] at [path]. Missing objects on the way are created; a non-object on the
     * way is replaced by an object.
     */
    fun with(root: JsonObject, path: String, value: JsonElement): JsonObject =
        withSegments(root, segments(path), value)

    private fun withSegments(node: JsonObject, segments: List<String>, value: JsonElement): JsonObject {
        val head = segments.first()
        val newChild = if (segments.size == 1) {
            value
        } else {
            withSegments(node[head] as? JsonObject ?: JsonObject(emptyMap()), segments.drop(1), value)
        }
        return JsonObject(LinkedHashMap(node).apply { put(head, newChild) })
    }

    /**
     * [overlay] on top of [base]: two objects are merged key by key (recursively), anything else is
     * replaced by [overlay]. So an entry holding an object that was stored before a new key was
     * added to the defaults still gets that key's default.
     */
    fun merge(base: JsonElement?, overlay: JsonElement): JsonElement {
        if (base !is JsonObject || overlay !is JsonObject) return overlay
        val result = LinkedHashMap<String, JsonElement>(base)
        for ((key, value) in overlay) {
            result[key] = merge(base[key], value)
        }
        return JsonObject(result)
    }

    /**
     * The effective config of [feature] for a server with [scopes]: [defaults], then every
     * matching entry, least specific scope first and, within a scope, shallower paths first.
     * Entries whose value is not valid JSON are skipped and reported through [onInvalid].
     *
     * Seeded defaults (global entries authored [ConfigEntry.DEFAULT_AUTHOR]) are skipped: they
     * only show the defaults in the store, and each server applies the [defaults] of its own
     * plugin version. Otherwise the last server to start (and seed) would decide the value of a
     * key nobody edited, for every server, without anyone being told.
     */
    fun resolve(
        feature: String,
        defaults: JsonObject,
        entries: Collection<ConfigEntry>,
        scopes: List<ConfigScope>,
        onInvalid: (ConfigEntry, Exception) -> Unit = { _, _ -> },
    ): JsonObject {
        val precedence = scopes.associate { it.key to it.precedence }
        val applicable = entries
            .filter { it.feature == feature && it.scope in precedence && !it.isSeededDefault }
            .sortedWith(compareBy({ precedence.getValue(it.scope) }, { it.key.count { c -> c == '.' } }, { it.key }))

        var result = defaults
        for (entry in applicable) {
            try {
                val value = json.parseToJsonElement(entry.value)
                result = with(result, entry.key, merge(get(result, entry.key), value))
            } catch (e: IllegalArgumentException) {
                onInvalid(entry, e)
            }
        }
        return result
    }

    /**
     * The defaults of [feature] as seeded into the store (its global entries authored
     * [ConfigEntry.DEFAULT_AUTHOR]). For a server that does not register [feature] itself and so
     * has no defaults from a jar: the admin commands use these to show, export and compare the
     * full config instead of only the edited keys. Entries that are not valid JSON are skipped.
     */
    fun seededDefaults(feature: String, entries: Collection<ConfigEntry>): JsonObject {
        var result = JsonObject(emptyMap())
        for (entry in entries.filter { it.feature == feature && it.isSeededDefault }.sortedBy { it.key.count { c -> c == '.' } }) {
            val value = runCatching { json.parseToJsonElement(entry.value) }.getOrNull() ?: continue
            result = with(result, entry.key, merge(get(result, entry.key), value))
        }
        return result
    }

    /** Each top-level key of [root] with its value as JSON text, as seeded into the store. */
    fun topLevel(root: JsonObject): Map<String, String> = root.mapValues { (_, value) -> value.toString() }

    /** Parses [text] as JSON; throws [IllegalArgumentException] when it is not valid JSON. */
    fun parse(text: String): JsonElement = json.parseToJsonElement(text)
}
