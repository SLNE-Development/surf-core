package dev.slne.surf.core.core.client.clan

import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.clan.redis.ClanChanges
import dev.slne.surf.core.core.client.clan.services.ClientClanService
import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.config.StoredConfig
import dev.slne.surf.core.core.common.clan.config.ClanConfig
import java.nio.file.Path

/**
 * Lifecycle of the clan feature on a client platform, driven by the platform's clan feature.
 */
object ClanClient {
    const val FEATURE = "clan"

    /** The clan config in the config store (feature `clan`); [ClanConfig.getConfig] reads it. */
    lateinit var config: StoredConfig<ClanConfig>
        private set

    /**
     * Registers the clan config in the config store (migrating the former `config.yml` in
     * [dataPath] once), creates the clan caches and subscribes to the network-wide clan changes
     * ([ClanChanges]). Must run before the shared Redis connection is established.
     */
    suspend fun load(dataPath: Path) {
        config = ConfigStore.register(FEATURE, legacyFile = dataPath.resolve("config.yml"))
        ClanConfig.use { config.value }
        ClientClanService.init()
        SurfCoreClient.redisApi.subscribeToEvents(ClanChanges)
    }
}
