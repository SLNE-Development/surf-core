package dev.slne.surf.core.paper.discordlink

import dev.slne.surf.core.core.client.config.FileConfig
import dev.slne.surf.core.core.client.config.FileConfigs
import org.spongepowered.configurate.objectmapping.ConfigSerializable
import org.spongepowered.configurate.objectmapping.meta.Comment

/**
 * The config of the `discord-link` gate, in `discord-link/config.yml` on each server. The gate is
 * off unless switched on there (`/surfcore discord-link enable` does), because the former plugin
 * was only installed on the survival servers.
 */
@ConfigSerializable
data class DiscordLinkConfig(
    @param:Comment("Players need a linked Discord account to join.")
    val enabled: Boolean = false,
    @param:Comment("Additionally, the linked Discord account must be a member of our Discord server.")
    val membershipRequired: Boolean = true,
)

object DiscordLinkConfigFile {
    lateinit var file: FileConfig<DiscordLinkConfig>
        private set

    suspend fun init() {
        file = FileConfigs.register(PaperDiscordLinkFeature.name, PaperDiscordLinkFeature.dataPath.resolve("config.yml"))
    }
}

/** Read on use, so a reload applies without a restart. */
val discordLinkConfig: DiscordLinkConfig get() = DiscordLinkConfigFile.file.value
