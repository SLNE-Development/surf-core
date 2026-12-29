package dev.slne.surf.core.core.client.playtime.config

import dev.slne.surf.core.core.client.config.FileConfig
import dev.slne.surf.core.core.client.config.FileConfigs
import java.nio.file.Path

/**
 * The playtime feature's config, in `playtime/config.yml` on each server. [load] must be called
 * once, by the platform feature in its load phase, before the config is read.
 *
 * The config is read on every playtime update, so a [reload] applies at once.
 */
object PlaytimeConfigManager {
    private lateinit var file: FileConfig<PlaytimeConfig>

    val config: PlaytimeConfig get() = file.value

    /** Whether [load] ran, so [config] can be read. */
    val isLoaded: Boolean get() = ::file.isInitialized

    suspend fun load(dataPath: Path) {
        file = FileConfigs.register(FEATURE, dataPath.resolve("config.yml"))
    }

    /** Reads the file again; `false` when that failed and the previous config stays active. */
    suspend fun reload(): Boolean = file.reload()

    const val FEATURE = "playtime"
}

val playtimeConfig get() = PlaytimeConfigManager.config
