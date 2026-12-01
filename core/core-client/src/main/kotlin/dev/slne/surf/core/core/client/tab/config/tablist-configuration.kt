package dev.slne.surf.core.core.client.tab.config

import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.config.StoredConfig
import dev.slne.surf.core.core.client.tab.platform.TabPlatform
import dev.slne.surf.core.core.client.tab.service.TablistService

/**
 * The tablist's config, stored in the config store as feature `tab` (global, with per-category
 * and per-server overrides). The former `tab/config.yml` is migrated once.
 *
 * Edits (`/surfcore config set tab header …`) reach every server at runtime: the header, footer
 * and entries are rendered again.
 */
object TablistConfigFile {
    const val FEATURE = "tab"

    lateinit var stored: StoredConfig<TablistConfig>
        private set

    suspend fun init() {
        stored = ConfigStore.register(FEATURE,legacyFile = TabPlatform.dataPath.resolve("config.yml"))
        stored.onChange { TablistService.reload() }
    }
}

val tablistConfig: TablistConfig get() = TablistConfigFile.stored.value
