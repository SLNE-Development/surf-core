package dev.slne.surf.core.core.client.config

import dev.slne.surf.api.core.config.manager.SpongeConfigManager
import dev.slne.surf.core.core.common.config.ConfigTree
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteIfExists
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlinx.serialization.json.JsonObject

/**
 * Converts a feature's config class (a Configurate `@ConfigSerializable` data class, as every
 * feature declares its config today) to and from JSON with surf-api's own Configurate setup
 * (serializers, naming, constraints such as `@PositiveNumber`), through a JSON file in [directory].
 *
 * The file is the effective config of the feature on this server, so it doubles as something
 * an admin can look at: `cache/effective/<name>.json` in the plugin folder.
 */
class ConfigCodec<T : Any>(private val type: Class<T>, directory: Path, name: String) {
    private val file: Path
    private val fileName = "$name.json"
    private val directory = directory.createDirectories()
    private val manager: SpongeConfigManager<T>

    /** The defaults of [type] as JSON (top-level keys in declaration order). */
    val defaults: JsonObject

    init {
        file = this.directory.resolve(fileName)
        file.deleteIfExists()
        manager = SpongeConfigManager.json(type, this.directory, fileName)
        defaults = read()
    }

    /** [value] as JSON. */
    @Synchronized
    fun encode(value: T): JsonObject {
        manager.config = value
        manager.save()
        return read()
    }

    /**
     * [json] as an instance of the config class. Throws when it does not fit the class (wrong
     * types, a constraint violated); the effective-config file then holds [json] until the next
     * successful decode.
     */
    @Synchronized
    fun decode(json: JsonObject): T {
        file.writeText(json.toString())
        return manager.reloadFromFile()
    }

    /** Removes the effective-config file, when this codec was only needed for a conversion. */
    @Synchronized
    internal fun deleteFile() {
        file.deleteIfExists()
    }

    private fun read(): JsonObject = ConfigTree.parse(file.readText()) as JsonObject
}
