package dev.slne.surf.core.core.client.config

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import org.spongepowered.configurate.BasicConfigurationNode
import org.spongepowered.configurate.yaml.NodeStyle
import org.spongepowered.configurate.yaml.YamlConfigurationLoader

/** JSON ↔ YAML for `/surfcore config export|import`. */
object ConfigYaml {
    fun toYaml(json: JsonObject): String {
        val node = BasicConfigurationNode.root()
        node.raw(toPlain(json))
        return YamlConfigurationLoader.builder().nodeStyle(NodeStyle.BLOCK).indent(2).buildAndSaveString(node)
    }

    fun fromYaml(yaml: String): JsonObject {
        val node = YamlConfigurationLoader.builder().buildAndLoadString(yaml)
        return fromPlain(node.raw()) as? JsonObject ?: JsonObject(emptyMap())
    }

    private fun toPlain(element: JsonElement): Any? = when (element) {
        is JsonNull -> null
        is JsonObject -> element.mapValuesTo(LinkedHashMap()) { (_, value) -> toPlain(value) }
        is JsonArray -> element.map(::toPlain)
        is JsonPrimitive -> when {
            element.isString -> element.content
            element.booleanOrNull != null -> element.booleanOrNull
            element.longOrNull != null -> element.longOrNull
            else -> element.doubleOrNull
        }
    }

    private fun fromPlain(value: Any?): JsonElement = when (value) {
        null -> JsonNull
        is Map<*, *> -> JsonObject(value.entries.associate { (key, item) -> key.toString() to fromPlain(item) })
        is Collection<*> -> JsonArray(value.map(::fromPlain))
        is Boolean -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        else -> JsonPrimitive(value.toString())
    }
}
