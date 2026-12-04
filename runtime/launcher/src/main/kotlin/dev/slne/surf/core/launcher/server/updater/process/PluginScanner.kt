package dev.slne.surf.core.launcher.server.updater.process

import dev.slne.surf.core.launcher.server.updater.PluginDescriptors
import dev.slne.surf.core.launcher.server.updater.UpdatablePlugin
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Finds the plugin jars in the top level of `plugins/` and reads their descriptors (Paper, Bukkit,
 * Velocity, Minestom). Plugins with the same id in two jars are skipped and reported.
 */
class PluginScanner(
    private val pluginsPath: Path,
    private val ignoredPluginIds: Set<String> = emptySet(),
    private val warning: (String) -> Unit = {},
    private val diagnostic: (String) -> Unit = {}
) {
    /**
     * The result of a scan: the plugins to update and the ids that must be left alone because they
     * are in the ignore list (also when not installed) or installed in more than one jar (lowercase).
     */
    data class Scan(val plugins: List<UpdatablePlugin>, val heldBack: Set<String>)

    suspend fun findPlugins(): List<UpdatablePlugin> = scan().plugins

    suspend fun scan(): Scan = withContext(Dispatchers.IO) {
        val ignored = ignoredPluginIds.map { it.lowercase() }.toSet()
        if (!Files.isDirectory(pluginsPath)) {
            return@withContext Scan(emptyList(), ignored)
        }

        val candidates = Files.list(pluginsPath).use { stream ->
            stream
                .filter(Files::isRegularFile)
                .filter(::hasJarExtension)
                .sorted()
                .toList()
        }
        val scannedPlugins = buildList {
            candidates.forEach { jarPath ->
                coroutineContext.ensureActive()
                readPlugin(jarPath)?.let(::add)
            }
        }.filterNot { plugin -> plugin.name.lowercase() in ignored }

        val duplicates = scannedPlugins
            .groupBy { it.name.lowercase() }
            .filterValues { it.size > 1 }
        duplicates.forEach { (pluginId, plugins) ->
            warning(
                "Duplicate plugin id $pluginId in " +
                        plugins.joinToString { it.jarPath.toString() } +
                        "; skipping all duplicates"
            )
        }

        Scan(
            plugins = scannedPlugins.filter { it.name.lowercase() !in duplicates },
            heldBack = ignored + duplicates.keys
        )
    }

    private fun readPlugin(jarPath: Path): UpdatablePlugin? = try {
        UpdatablePlugin.from(PluginDescriptors.read(jarPath), jarPath)
    } catch (exception: CancellationException) {
        throw exception
    } catch (exception: Exception) {
        diagnostic(
            "Could not scan $jarPath: " +
                    (exception.message ?: exception::class.simpleName.orEmpty())
        )
        null
    }

    private fun hasJarExtension(path: Path) = path.fileName
        .toString()
        .substringAfterLast('.', missingDelimiterValue = "")
        .equals("jar", ignoreCase = true)
}
