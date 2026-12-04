package dev.slne.surf.core.launcher.server.platform

import java.nio.file.Files
import java.nio.file.Path
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.SafeConstructor

/**
 * The server's identity has exactly one source: the `config.yml` of the surf-core plugin
 * (`plugins/surf-core-<platform>/config.yml`, key `server-name`), the file the plugin itself
 * registers the server with. The launcher only reads it.
 */
object ServerIdentity {
    private const val SERVER_NAME_KEY = "server-name"

    fun configPath(pluginsPath: Path, platform: ServerPlatform): Path =
        pluginsPath.resolve(platform.corePluginDirectory).resolve("config.yml")

    /**
     * The configured server name, or `null` while the file is missing (first start, before the
     * plugin wrote it), unreadable, or the name is still `unknown`/blank.
     */
    fun readServerName(pluginsPath: Path, platform: ServerPlatform): String? {
        val path = configPath(pluginsPath, platform)
        if (!Files.isRegularFile(path)) {
            return null
        }

        val data = runCatching {
            Files.newBufferedReader(path).use { reader ->
                Yaml(SafeConstructor(LoaderOptions())).load<Any?>(reader) as? Map<*, *>
            }
        }.getOrNull() ?: return null

        return data[SERVER_NAME_KEY]
            ?.toString()
            ?.trim()
            ?.takeUnless { it.isEmpty() || it.equals("unknown", ignoreCase = true) }
    }
}
