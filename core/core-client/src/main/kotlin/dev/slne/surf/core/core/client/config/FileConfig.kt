package dev.slne.surf.core.core.client.config

import dev.slne.surf.api.core.config.manager.SpongeConfigManager
import dev.slne.surf.api.core.util.logger
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteIfExists
import kotlin.io.path.exists
import kotlin.io.path.moveTo
import kotlin.io.path.name
import kotlin.io.path.writeText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

/**
 * A config that differs per server and therefore lives in a YAML [file] on each of them, not in the
 * [ConfigStore]. Registered with [FileConfigs.register].
 *
 * These configs were in the config store in 3.0 to 3.3. While [file] does not exist, the values the
 * store holds for this server (global, category and server entries) are written to it, so nothing an
 * admin set there is lost; from then on only the file counts. When the store cannot be reached, those
 * values (from its cache) are only used in memory and the file is written once it answers, so that a
 * file full of defaults never hides them.
 *
 * [value] is read on every use; edits of the file apply after [reload].
 */
class FileConfig<T : Any> internal constructor(
    val feature: String,
    /** The top-level key the values had in the config store, or `null` when it was the whole feature. */
    val section: String?,
    private val type: Class<T>,
    val file: Path,
) {
    private val log = logger()
    private val listeners = CopyOnWriteArrayList<(T) -> Unit>()

    @Volatile
    private var current: T? = null

    /** The current config; read it each time, it is replaced on [reload] and [update]. */
    val value: T get() = current ?: error("$file is not loaded yet")

    /** Calls [listener] after every successful [reload] and [update]. */
    fun onChange(listener: (T) -> Unit) {
        listeners += listener
    }

    /**
     * The first load. Never throws: an unreadable file is left untouched and the store's values are
     * used until it is fixed and reloaded.
     */
    internal suspend fun load() {
        val stored = ConfigStore.storedValues(feature, section, type)
        current = stored.value
        if (file.exists() || ConfigStore.online) {
            if (!withContext(Dispatchers.IO) { read(stored.json) }) {
                log.atSevere().log("%s could not be loaded, using the values of the config store until it is fixed", file)
            }
            return
        }
        log.atWarning().log("%s does not exist; it is written once the config store is reachable", file)
        ConfigStore.whenOnline { if (!file.exists()) reload() }
    }

    /**
     * Reads [file] again (writing it from the config store if it is gone). Returns `false`, keeping the
     * current value, when the file is invalid or missing while the store is unreachable.
     */
    suspend fun reload(): Boolean {
        if (!file.exists() && !ConfigStore.online) return false
        val stored = if (file.exists()) null else ConfigStore.storedValues(feature, section, type).json
        if (!withContext(Dispatchers.IO) { read(stored) }) return false
        notifyListeners()
        return true
    }

    /**
     * Applies [change] to what [file] currently says and saves it. Returns `false`, changing nothing,
     * in the cases [reload] does.
     */
    suspend fun update(change: (T) -> T): Boolean {
        if (!file.exists() && !ConfigStore.online) return false
        val stored = if (file.exists()) null else ConfigStore.storedValues(feature, section, type).json
        if (!withContext(Dispatchers.IO) { read(stored, change) }) return false
        notifyListeners()
        return true
    }

    /** Loads [file], creating it from [initial] first if it does not exist; saves it when [change] is given. */
    @Synchronized
    private fun read(initial: JsonObject?, change: ((T) -> T)? = null): Boolean = try {
        if (initial != null && !file.exists()) write(initial)
        // A new manager each time: it starts from the file alone, so keys removed there are gone.
        val manager = SpongeConfigManager.yaml(type, file.parent, file.name)
        if (change != null) {
            manager.config = change(manager.config)
            manager.save()
        }
        current = manager.config
        true
    } catch (e: Exception) {
        log.atSevere().withCause(e).log("Could not load %s", file)
        false
    }

    /** Written aside and moved, so a crash cannot leave half a file that hides the stored values. */
    private fun write(json: JsonObject) {
        file.parent.createDirectories()
        val temporary = file.resolveSibling("${file.name}.tmp")
        try {
            temporary.writeText(ConfigYaml.toYaml(json))
            temporary.moveTo(file, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            temporary.deleteIfExists()
        }
        log.atInfo().log("Wrote %s with the values of the config store", file)
    }

    private fun notifyListeners() {
        val loaded = value
        for (listener in listeners) {
            try {
                listener(loaded)
            } catch (e: Exception) {
                log.atSevere().withCause(e).log("Config listener of %s failed", file)
            }
        }
    }
}
