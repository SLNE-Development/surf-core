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
    suspend fun findPlugins(): List<UpdatablePlugin> = withContext(Dispatchers.IO) {
        if (!Files.isDirectory(pluginsPath)) {
            return@withContext emptyList()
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
        }.filterNot { plugin -> ignoredPluginIds.any { it.equals(plugin.name, ignoreCase = true) } }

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

        scannedPlugins.filter { it.name.lowercase() !in duplicates }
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
