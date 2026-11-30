package dev.slne.surf.core.core.client.config

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.core.common.config.ConfigEntry
import dev.slne.surf.core.core.common.config.ConfigScope
import dev.slne.surf.core.core.common.config.ConfigTree
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * The config of one feature (or of one [section] of it) as stored in the config store, see
 * [ConfigStore.register]. [value] always holds the current effective config of this server and
 * is replaced (and [onChange] listeners called) when an entry changes anywhere in the network.
 */
class StoredConfig<T : Any> internal constructor(
    val feature: String,
    /** The top-level key this config lives under, or `null` when it is the whole feature. */
    val section: String?,
    internal val codec: ConfigCodec<T>,
) {
    private val log = logger()
    private val listeners = CopyOnWriteArrayList<(T) -> Unit>()

    /** The defaults of the whole feature tree this config contributes (wrapped in [section]). */
    internal val treeDefaults: JsonObject =
        if (section == null) codec.defaults else JsonObject(mapOf(section to codec.defaults))

    /** Values of a legacy config file used while the store is unreachable (never stored). */
    @Volatile
    internal var localOverrides: JsonObject? = null

    @Volatile
    var json: JsonObject = codec.defaults
        private set

    @Volatile
    var value: T = codec.decode(codec.defaults)
        private set

    /** The dot-separated store key of [path] inside this config. */
    fun key(path: String): String = if (section == null) path else "$section.$path"

    /** Calls [listener] with the new value whenever it changes (not for the current value). */
    fun onChange(listener: (T) -> Unit) {
        listeners += listener
    }

    /**
     * Recomputes [value] from [entries] for a server with [scopes]. A result that does not fit the
     * config class is logged and the previous value kept.
     */
    @Synchronized
    internal fun apply(entries: Collection<ConfigEntry>, scopes: List<ConfigScope>) {
        var tree = ConfigTree.resolve(feature, treeDefaults, entries, scopes) { entry, e ->
            log.atWarning().log("Ignoring config entry %s %s %s: not valid JSON (%s)", entry.feature, entry.scope, entry.key, e.message)
        }
        localOverrides?.let { tree = ConfigTree.merge(tree, it) as JsonObject }
        val resolved = if (section == null) tree else tree[section] as? JsonObject ?: codec.defaults
        if (resolved == json) return

        val decoded = try {
            codec.decode(resolved)
        } catch (e: Exception) {
            log.atSevere().withCause(e).log("Config of %s%s does not fit its class, keeping the previous one", feature, section?.let { ".$it" } ?: "")
            return
        }
        json = resolved
        value = decoded
        for (listener in listeners) {
            try {
                listener(decoded)
            } catch (e: Exception) {
                log.atSevere().withCause(e).log("Config listener of %s failed", feature)
            }
        }
    }

    /** The value at [path] (inside this config) of the effective config, or `null`. */
    fun get(path: String): JsonElement? = ConfigTree.get(json, path)
}
