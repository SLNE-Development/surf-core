package dev.slne.surf.core.core.common.server.config

import dev.slne.surf.api.core.config.manager.SpongeConfigManager
import dev.slne.surf.api.core.config.surfConfigApi
import java.nio.file.Path
import dev.slne.surf.core.api.SurfCoreApi

/**
 * This server's `config.yml`: its identity in the network (name, display name, category, UUID,
 * standalone). Read once at start; the registry, the config store and the feature switches are
 * built from it, so it is never reloaded at runtime (a changed name would leave the old registry
 * entry behind and break `SurfCoreApi.currentServer()`). [changesOnDisk] tells what a restart would
 * change.
 */
class SurfServerConfiguration(
    private val dataPath: Path
) {
    private val configManager: SpongeConfigManager<SurfServerConfig>

    init {
        surfConfigApi.createSpongeYmlConfig(
            SurfServerConfig::class.java,
            dataPath,
            "config.yml"
        )

        configManager = surfConfigApi.getSpongeConfigManagerForConfig(SurfServerConfig::class.java)
        configManager.reloadFromFile()
    }

    val config get() = configManager.config

    /** The fields of `config.yml` on disk that differ from the running ones (need a restart). */
    fun changesOnDisk(): List<String> {
        val onDisk = SpongeConfigManager.yaml(SurfServerConfig::class.java, dataPath, "config.yml").config
        return config.differencesTo(onDisk)
    }
}
