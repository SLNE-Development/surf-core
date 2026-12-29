package dev.slne.surf.core.core.client.config

import java.nio.file.Path

/**
 * The configs kept in a file on each server ([FileConfig]) instead of the [ConfigStore].
 */
object FileConfigs {
    /**
     * The features with a file config: the top-level key it had in the store, or `null` when the whole
     * feature is one. Known on every platform (also where the feature does not run), so that
     * `/surfcore config` never writes an entry no server reads any more.
     */
    private val managed: Map<String, String?> = mapOf(
        "discord-link" to null,
        "essentials" to "minestom",
        "minimap" to null,
        "playtime" to null,
        "queue" to "server",
        "vanish" to null,
    )

    /** Loads the config class [type] from [file], see [FileConfig]. */
    suspend fun <T : Any> register(feature: String, type: Class<T>, file: Path, section: String? = null): FileConfig<T> {
        require(feature in managed && managed[feature].let { it == null || it == section }) {
            "$feature${section?.let { ".$it" }.orEmpty()} is not listed as a file config"
        }
        return FileConfig(feature, section, type, file).also { it.load() }
    }

    /** [register] for a reified [T]. */
    suspend inline fun <reified T : Any> register(feature: String, file: Path, section: String? = null): FileConfig<T> =
        register(feature, T::class.java, file, section)

    /** Whether [path] of [feature] (`null`: all of it) is in a file, so its store entries are not read. */
    fun manages(feature: String, path: String?): Boolean {
        if (feature !in managed) return false
        val section = managed[feature] ?: return true
        return path != null && path.substringBefore('.') == section
    }
}
