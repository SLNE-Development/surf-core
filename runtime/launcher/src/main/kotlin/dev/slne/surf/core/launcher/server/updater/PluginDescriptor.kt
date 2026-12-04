package dev.slne.surf.core.launcher.server.updater

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import dev.slne.surf.core.launcher.server.platform.ServerPlatform
import java.nio.file.Path
import java.util.jar.JarFile
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.SafeConstructor

/** What a plugin jar says about itself in its descriptor. */
data class PluginDescriptor(
    val id: String,
    val version: String,
    val descriptorName: String,
    val platform: ServerPlatform?,
    /** `api-version` of a Paper/Bukkit descriptor (the Minecraft line the jar is built for). */
    val apiVersion: String?,
    /** `website` (Paper/Bukkit) or `url`/`website` (Velocity/Minestom), if any. */
    val sourceUrl: String?
)

object PluginDescriptors {
    private val jsonMapper = ObjectMapper()

    /** Reads the descriptor of [jar]; throws when the jar has none or it lacks id/version. */
    fun read(jar: Path): PluginDescriptor = JarFile(jar.toFile()).use { file ->
        val entry = ServerPlatform.allDescriptors.firstNotNullOfOrNull(file::getJarEntry)
            ?: error("no supported plugin descriptor found")
        val platform = ServerPlatform.forDescriptor(entry.name)

        file.getInputStream(entry).use { input ->
            if (entry.name.endsWith(".json")) {
                val node = jsonMapper.readTree(input) ?: error("empty JSON descriptor")
                PluginDescriptor(
                    id = node.text("id") ?: error("descriptor has no plugin id"),
                    version = node.text("version") ?: error("descriptor has no version"),
                    descriptorName = entry.name,
                    platform = platform,
                    apiVersion = null,
                    sourceUrl = node.text("url") ?: node.text("website")
                )
            } else {
                val data = Yaml(SafeConstructor(LoaderOptions())).load<Any?>(input) as? Map<*, *>
                    ?: error("empty YAML descriptor")
                PluginDescriptor(
                    id = data.text("name") ?: error("descriptor has no plugin name"),
                    version = data.text("version") ?: error("descriptor has no version"),
                    descriptorName = entry.name,
                    platform = platform,
                    apiVersion = data.text("api-version"),
                    sourceUrl = data.text("website")
                )
            }
        }
    }

    private fun JsonNode.text(field: String): String? =
        get(field)?.takeIf { it.isValueNode }?.asText()?.trim()?.takeIf(String::isNotEmpty)

    private fun Map<*, *>.text(key: String): String? =
        this[key]?.toString()?.trim()?.takeIf(String::isNotEmpty)
}
