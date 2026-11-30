package dev.slne.surf.core.paper.discordlink

import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.config.StoredConfig
import org.spongepowered.configurate.objectmapping.ConfigSerializable
import org.spongepowered.configurate.objectmapping.meta.Comment

/**
 * The config of the `discord-link` gate, in the config store as feature `discord-link`. The gate
 * is off unless switched on (usually per server: `/surfcore discord-link enable` writes
 * `server:<name>`), because the former plugin was only installed on the survival servers.
 */
@ConfigSerializable
data class DiscordLinkConfig(
    @param:Comment("Players need a linked Discord account to join.")
    val enabled: Boolean = false,
    @param:Comment("Additionally, the linked Discord account must be a member of our Discord server.")
    val membershipRequired: Boolean = true,
)

object DiscordLinkConfigFile {
    lateinit var stored: StoredConfig<DiscordLinkConfig>
        private set

    /** The former `discord-link/config.yml` (phase A's local file) is migrated once. */
    suspend fun init() {
        stored = ConfigStore.register(
            PaperDiscordLinkFeature.name,
            legacyFile = PaperDiscordLinkFeature.dataPath.resolve("config.yml"),
        )
    }
}

/** Read on use, so edits in the store apply without a restart. */
val discordLinkConfig: DiscordLinkConfig get() = DiscordLinkConfigFile.stored.value
