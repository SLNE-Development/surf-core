package dev.slne.surf.core.core.client.playtime.config

import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.config.StoredConfig
import java.nio.file.Path

/**
 * The playtime feature's config, stored in the config store as feature `playtime`. The former
 * `config.yml` of the feature is migrated once. [load] must be called once, by the platform
 * feature in its load phase, before the config is read.
 *
 * The config is read on every playtime update, so edits apply at runtime.
 */
object PlaytimeConfigManager {
    lateinit var stored: StoredConfig<PlaytimeConfig>
        private set

    val config: PlaytimeConfig get() = stored.value

    /** Whether [load] ran, so [config] can be read. */
    val isLoaded: Boolean get() = ::stored.isInitialized

    suspend fun load(dataPath: Path) {
        stored = ConfigStore.register(FEATURE, legacyFile = dataPath.resolve("config.yml"))
    }

    suspend fun reload() {
        ConfigStore.reloadFeature(FEATURE)
    }

    private const val FEATURE = "playtime"
}

val playtimeConfig get() = PlaytimeConfigManager.config
