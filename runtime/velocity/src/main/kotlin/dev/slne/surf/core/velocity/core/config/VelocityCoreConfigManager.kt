package dev.slne.surf.core.velocity.core.config

import dev.slne.surf.api.core.config.manager.SpongeConfigManager
import dev.slne.surf.api.core.config.surfConfigApi
import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.config.StoredConfig
import dev.slne.surf.core.velocity.plugin
import kotlin.io.path.copyTo
import kotlin.io.path.exists

private const val FILE_NAME = "velocity-config.yml"

/**
 * The domains formerly in `velocity-config.yml`, copied aside before that file is loaded (and
 * rewritten without them), so [VelocityCoreConfigManager.registerSettings] can migrate them into
 * the config store; the copy is then renamed to `*.migrated`.
 */
private const val LEGACY_DOMAINS_FILE_NAME = "velocity-config.domains.yml"

class VelocityCoreConfigManager {
    private val configManager: SpongeConfigManager<VelocityCoreConfig>

    /** The login domains in the config store (feature `core`), see [registerSettings]. */
    lateinit var settings: StoredConfig<VelocityCoreSettings>
        private set

    init {
        copyLegacyDomains()
        surfConfigApi.createSpongeYmlConfig(
            VelocityCoreConfig::class.java,
            plugin.dataPath,
            FILE_NAME
        )
        configManager = surfConfigApi.getSpongeConfigManagerForConfig(
            VelocityCoreConfig::class.java
        )
        reload()
    }

    private fun copyLegacyDomains() {
        val file = plugin.dataPath.resolve(FILE_NAME)
        val copy = plugin.dataPath.resolve(LEGACY_DOMAINS_FILE_NAME)
        val migrated = plugin.dataPath.resolve("$LEGACY_DOMAINS_FILE_NAME.migrated")
        if (file.exists() && !copy.exists() && !migrated.exists()) {
            file.copyTo(copy)
        }
    }

    /**
     * Registers the login domains in the config store. Must run after the store started, i.e. in
     * the feature's load phase.
     */
    suspend fun registerSettings() {
        settings = ConfigStore.register(
            "core",
            legacyFile = plugin.dataPath.resolve(LEGACY_DOMAINS_FILE_NAME)
        )
    }

    fun reload() {
        configManager.reloadFromFile()
    }

    /** `velocity-config.yml`: only the connection address. */
    val config get() = configManager.config
}
