package dev.slne.surf.core.core.client.tab.config

import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.config.StoredConfig
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.tab.platform.TabPlatform
import dev.slne.surf.core.core.client.tab.service.TablistService

/**
 * The tablist's config, stored in the config store as feature `tab` (global, with per-category
 * and per-server overrides). The former `tab/config.yml` is migrated once.
 *
 * The header and footer themselves are translations ([TablistTexts]); the config only replaces them,
 * for example on one server. Edits of either reach every server at runtime: the header, footer and
 * entries are rendered again.
 */
object TablistConfigFile {
    const val FEATURE = "tab"

    lateinit var stored: StoredConfig<TablistConfig>
        private set

    suspend fun init() {
        stored = ConfigStore.register(FEATURE, legacyFile = TabPlatform.dataPath.resolve("config.yml"))
        stored.onChange { TablistService.reload() }
        // Unchanged texts cost nothing: the analysed templates and their renders are reused.
        SurfTranslations.onReload { TablistService.refreshHeaderFooter() }
    }
}

val tablistConfig: TablistConfig get() = TablistConfigFile.stored.value
