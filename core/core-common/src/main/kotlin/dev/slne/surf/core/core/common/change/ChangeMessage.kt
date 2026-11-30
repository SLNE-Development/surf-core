package dev.slne.surf.core.core.common.change

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * One message received on [Changes.CHANNEL]: its [type] and the whole JSON object ([fields],
 * including `type`). Unknown fields are kept, so newer publishers can add fields without breaking
 * older servers.
 */
data class ChangeMessage(val type: String, val fields: JsonObject) {
    /** The string field [name], or `null` when it is missing or not a string. */
    fun string(name: String): String? = (fields[name] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

    /** The string array field [name] (non-string elements skipped), or `null` when it is missing. */
    fun strings(name: String): List<String>? = (fields[name] as? JsonArray)
        ?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }

    operator fun get(name: String): JsonElement? = fields[name]

    override fun toString(): String = fields.toString()
}

internal object ChangeMessages {
    private val json = Json { ignoreUnknownKeys = true }

    /** Parses [raw]; `null` when it is not a JSON object with a string `type`. */
    fun parse(raw: String): ChangeMessage? {
        val element = runCatching { json.parseToJsonElement(raw) }.getOrNull() as? JsonObject ?: return null
        val type = (element[Changes.TYPE_FIELD] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
        if (type.isBlank()) return null
        return ChangeMessage(type, element)
    }
}
