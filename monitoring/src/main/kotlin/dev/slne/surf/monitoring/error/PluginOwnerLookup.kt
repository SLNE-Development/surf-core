package dev.slne.surf.monitoring.error

import java.util.concurrent.ConcurrentHashMap

/**
 * A loaded plugin as error attribution sees it: its [name] and the class loader that defined its
 * classes.
 */
data class LoadedPlugin(val name: String, val classLoader: ClassLoader)

/**
 * Which plugin defined a class, by name, on every platform.
 *
 * Every platform gives each plugin its own class loader. The class name is resolved through each
 * plugin's loader without initialising it, and only the loader that *defined* the class counts: a
 * plugin's loader also sees the server's and its dependencies' classes through its parents.
 *
 * Results are cached by class name and the cache is dropped wholesale when it grows too big; the
 * working set is a few hundred names. Called off the server thread where possible (Log4j2's async
 * logger thread on Paper), it never throws.
 */
class PluginOwnerLookup(private val plugins: () -> Collection<LoadedPlugin>) : (String) -> String? {
    private val cache = ConcurrentHashMap<String, Any>()
    private val absent = Any()

    override fun invoke(className: String): String? {
        cache[className]?.let { return it as? String }
        val loaded = runCatching { plugins() }.getOrDefault(emptyList())
        // Before the server knows its plugins (Paper's bootstrap phase) nothing is cached, so a
        // later lookup of the same class still finds its plugin.
        if (loaded.isEmpty()) return null
        if (cache.size > MAX_CACHE) cache.clear()
        val owner = lookup(className, loaded)
        cache[className] = owner ?: absent
        return owner
    }

    /** The set of plugins changed (a plugin was loaded or unloaded). */
    fun invalidate() = cache.clear()

    /** The names of the loaded plugins (empty while the server does not know them yet). */
    fun pluginNames(): List<String> = runCatching { plugins().map { it.name } }.getOrDefault(emptyList())

    private fun lookup(className: String, loaded: Collection<LoadedPlugin>): String? {
        for (plugin in loaded) {
            // initialize = false: resolving a name must never run someone else's static initialiser.
            val type = runCatching { Class.forName(className, false, plugin.classLoader) }.getOrNull() ?: continue
            if (type.classLoader === plugin.classLoader) return plugin.name
        }
        return null
    }

    private companion object {
        const val MAX_CACHE = 4096
    }
}
