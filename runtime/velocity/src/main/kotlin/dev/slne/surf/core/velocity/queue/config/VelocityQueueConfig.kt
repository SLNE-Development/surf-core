package dev.slne.surf.core.velocity.queue.config

import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.config.StoredConfig
import dev.slne.surf.core.velocity.queue.QueueVelocityFeature
import org.spongepowered.configurate.objectmapping.ConfigSerializable

/**
 * The proxy's queue settings, stored in the config store as feature `queue`, section `proxy`
 * (e.g. `/surfcore config set queue proxy.reconnect.enabled false --server <proxy>`). The former `velocity.yml`
 * is migrated once. Read on every connect/disconnect, so edits apply at runtime.
 */
@ConfigSerializable
data class VelocityQueueConfig(
    val reconnect: ReconnectConfig = ReconnectConfig(),
) {
    companion object {
        const val FEATURE = "queue"
        const val SECTION = "proxy"

        lateinit var stored: StoredConfig<VelocityQueueConfig>
            private set

        /** Registers the config; must be called once, by [QueueVelocityFeature] in its load phase. */
        suspend fun init() {
            stored = ConfigStore.register(
                FEATURE,
                SECTION,
                legacyFile = QueueVelocityFeature.dataDirectory.resolve("velocity.yml"),
            )
        }

        fun getConfig(): VelocityQueueConfig = stored.value

        /** Reloads the queue config from the config store; used by `/surfcorevelocity queue reload`. */
        suspend fun reload() {
            ConfigStore.reloadFeature(FEATURE)
        }
    }
}
