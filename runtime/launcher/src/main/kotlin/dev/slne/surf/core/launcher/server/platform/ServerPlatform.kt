package dev.slne.surf.core.launcher.server.platform

import java.nio.file.Files
import java.nio.file.Path
import java.util.jar.JarFile

/**
 * Everything the launcher knows about a server platform, in one place: the plugin descriptor of
 * its jars, the folders of surf-redis and surf-core, the suffix of the plugin ids and the console
 * line that marks the server as started.
 */
enum class ServerPlatform(
    val id: String,
    /** Descriptor file names of this platform's plugin jars, most specific first. */
    val descriptors: List<String>,
    val redisPluginDirectory: String,
    val corePluginDirectory: String,
    /** Console line that marks the server as started; `null` when only the ping can tell. */
    val defaultStartedPattern: Regex?
) {
    PAPER(
        id = "paper",
        descriptors = listOf("paper-plugin.yml", "plugin.yml"),
        redisPluginDirectory = "surf-redis-paper",
        corePluginDirectory = "surf-core-paper",
        defaultStartedPattern = DONE_PATTERN
    ),
    VELOCITY(
        id = "velocity",
        descriptors = listOf("velocity-plugin.json"),
        redisPluginDirectory = "surf-redis-velocity",
        corePluginDirectory = "surf-core-velocity",
        defaultStartedPattern = DONE_PATTERN
    ),
    MINESTOM(
        id = "minestom",
        descriptors = listOf("minestom-plugin.json"),
        redisPluginDirectory = "surf-redis-minestom",
        corePluginDirectory = "surf-core-minestom",
        defaultStartedPattern = null
    );

    /** The id suffix of surf plugins built for this platform, e.g. `-paper`. */
    val pluginSuffix: String get() = "-$id"

    companion object {
        /** Every descriptor name the scanner understands, most specific first. */
        val allDescriptors: List<String> = entries.flatMap { it.descriptors }

        fun byId(id: String): ServerPlatform? =
            entries.firstOrNull { it.id.equals(id.trim(), ignoreCase = true) }

        fun forDescriptor(descriptorName: String): ServerPlatform? =
            entries.firstOrNull { descriptorName in it.descriptors }

        /** The platform whose suffix ends or is contained in [pluginId] (`surf-core-paper` -> PAPER). */
        fun forPluginId(pluginId: String): ServerPlatform? {
            val lower = pluginId.lowercase()
            return entries.firstOrNull { lower.endsWith(it.pluginSuffix) }
                ?: entries.firstOrNull { lower.contains("${it.pluginSuffix}-") }
        }

        /**
         * Detects the platform of the server in [pluginsPath]: a configured [configured] value wins;
         * then the surf-core or surf-redis plugin folder; then the descriptors of the jars.
         */
        fun detect(pluginsPath: Path, configured: String?): ServerPlatform? {
            configured?.takeUnless { it.isBlank() || it.equals("auto", ignoreCase = true) }?.let { value ->
                return byId(value)
            }

            entries.firstOrNull { Files.isDirectory(pluginsPath.resolve(it.corePluginDirectory)) }
                ?.let { return it }
            entries.firstOrNull { Files.isDirectory(pluginsPath.resolve(it.redisPluginDirectory)) }
                ?.let { return it }

            if (!Files.isDirectory(pluginsPath)) {
                return null
            }
            val counts = Files.list(pluginsPath).use { stream ->
                stream
                    .filter { Files.isRegularFile(it) && it.fileName.toString().endsWith(".jar", ignoreCase = true) }
                    .toList()
            }.mapNotNull(::descriptorPlatform).groupingBy { it }.eachCount()

            return counts.maxByOrNull { it.value }?.key
        }

        private fun descriptorPlatform(jar: Path): ServerPlatform? = runCatching {
            JarFile(jar.toFile()).use { file ->
                allDescriptors.firstOrNull { file.getJarEntry(it) != null }?.let(::forDescriptor)
            }
        }.getOrNull()
    }
}

/** `[12:00:00 INFO]: Done (3.456s)! For help, type "help"` (Paper) and `Done (1.23s)!` (Velocity). */
private val DONE_PATTERN = Regex("""\bDone \(\d+(?:[.,]\d+)?s\)!""")
