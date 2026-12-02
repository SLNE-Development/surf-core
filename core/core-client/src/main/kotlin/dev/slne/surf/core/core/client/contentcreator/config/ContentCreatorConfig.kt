package dev.slne.surf.core.core.client.contentcreator.config

import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.config.StoredConfig
import dev.slne.surf.core.core.client.contentcreator.client.ContentClientManager
import dev.slne.surf.core.core.client.contentcreator.platform.ContentCreatorPlatform
import org.spongepowered.configurate.objectmapping.ConfigSerializable

/**
 * The content creator config, stored in the config store as feature `contentcreator`. The
 * Twitch credentials are not part of it, see [TwitchConfig].
 */
@ConfigSerializable
data class ContentCreatorConfig(
    val liveTag: String = "<red>●</red>",

    val liveStateRefreshSeconds: Long = 60,
)

private const val FEATURE = "contentcreator"

private lateinit var stored: StoredConfig<ContentCreatorConfig>

/** The current configuration; read it on every use so that edits take effect. */
val config: ContentCreatorConfig get() = stored.value

/**
 * Registers the config in the config store (migrating the former `config.yml` once) and returns
 * it. Must be called once, by the platform feature in its load phase. A changed
 * [ContentCreatorConfig.liveStateRefreshSeconds] restarts the periodic live state refresh.
 */
suspend fun loadContentCreatorConfig(): ContentCreatorConfig {
    stored = ConfigStore.register(FEATURE, legacyFile = ContentCreatorPlatform.dataPath.resolve("config.yml"))
    var refreshSeconds = stored.value.liveStateRefreshSeconds
    stored.onChange { new ->
        if (new.liveStateRefreshSeconds != refreshSeconds) {
            refreshSeconds = new.liveStateRefreshSeconds
            ContentClientManager.restartRefresh()
        }
    }
    return config
}

/**
 * Reloads the configuration from the config store (`/surfcore contentcreator reload`). The
 * Twitch client keeps the credentials it was started with until the next restart.
 *
 * @return `false` when the microservice could not be reached (the current values stay)
 */
suspend fun reloadContentCreatorConfig(): Boolean = ConfigStore.reloadFeature(FEATURE)
