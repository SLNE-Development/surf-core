package dev.slne.surf.core.core.common.clan.config

import org.spongepowered.configurate.objectmapping.ConfigSerializable

/**
 * The clan config. Clients keep it in the config store as feature `clan` (see `ClanClient` in
 * core-client) and install it with [use]; everything else gets the defaults.
 */
@ConfigSerializable
data class ClanConfig(
    val whitelistedTags: List<String> = emptyList()
) {
    companion object {
        @Volatile
        private var source: () -> ClanConfig = { ClanConfig() }

        /** Makes [getConfig] read the current config from [source]. */
        fun use(source: () -> ClanConfig) {
            this.source = source
        }

        fun getConfig(): ClanConfig = source()
    }
}
