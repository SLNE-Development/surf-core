package dev.slne.surf.monitoring.loki

import java.util.*
import java.util.concurrent.ConcurrentHashMap

/**
 * Which plugin a log line belongs to, from its logger name (the `plugin` metadata of every line):
 *
 * - Paper and Velocity name each plugin's logger after the plugin (`MyPlugin`, `[MyPlugin]`,
 *   the Velocity plugin id), so a logger name that is a plugin name is that plugin;
 * - loggers named after a class (`com.example.MyListener`, the usual SLF4J/Log4j2 style) belong to
 *   the plugin whose class loader defined that class ([ownerOf]).
 *
 * Runs on the shipping thread. Results are cached by logger name; the cache is dropped when the
 * set of plugins changes size or grows too big.
 */
class LoggerAttribution(
    private val pluginNames: () -> Collection<String>,
    private val ownerOf: (String) -> String?,
) : (String) -> String? {
    private val cache = ConcurrentHashMap<String, Any>()
    private val absent = Any()

    @Volatile
    private var byLowerName: Map<String, String> = emptyMap()

    override fun invoke(loggerName: String): String? {
        if (loggerName.isEmpty()) return null
        refreshNames()
        cache[loggerName]?.let { return it as? String }
        if (cache.size > MAX_CACHE) cache.clear()
        val plugin = resolve(loggerName)
        cache[loggerName] = plugin ?: absent
        return plugin
    }

    private fun refreshNames() {
        val names = runCatching { pluginNames() }.getOrDefault(emptyList())
        if (names.size == byLowerName.size) return
        byLowerName = names.associateBy { it.lowercase(Locale.ROOT) }
        cache.clear()
    }

    private fun resolve(loggerName: String): String? {
        val bare = loggerName.removePrefix("[").removeSuffix("]").trim()
        byLowerName[bare.lowercase(Locale.ROOT)]?.let { return it }
        if ('.' !in bare || ' ' in bare) return null
        return runCatching { ownerOf(bare) }.getOrNull()
    }

    private companion object {
        const val MAX_CACHE = 4096
    }
}
