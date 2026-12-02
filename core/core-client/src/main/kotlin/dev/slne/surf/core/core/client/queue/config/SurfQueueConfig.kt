package dev.slne.surf.core.core.client.queue.config

import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.config.StoredConfig
import java.nio.file.Path
import org.spongepowered.configurate.objectmapping.ConfigSerializable

/**
 * The queue settings of game servers, stored in the config store as feature `queue`, section
 * `server` (`/surfcore config set queue server.<key> <value> --server <name>`). The
 * former `config.yml` of the feature is migrated once. Read on every transfer tick, so edits
 * apply at runtime.
 */
@ConfigSerializable
data class SurfQueueConfig(
    val maxTransfersPerSecond: Int = 20,
) {
    companion object {
        const val FEATURE = "queue"
        const val SECTION = "server"

        lateinit var stored: StoredConfig<SurfQueueConfig>
            private set

        /** Registers the config; must be called once, by the platform feature in its load phase. */
        suspend fun init(dataPath: Path) {
            stored = ConfigStore.register(FEATURE, SECTION, legacyFile = dataPath.resolve("config.yml"))
        }

        fun getConfig(): SurfQueueConfig = stored.value

        /** Reloads the queue config from the config store; used by `/surfcore queue reload`. */
        suspend fun reload() {
            ConfigStore.reloadFeature(FEATURE)
        }
    }
}
