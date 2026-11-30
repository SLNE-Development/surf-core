package dev.slne.surf.core.paper.discordlink

import dev.slne.surf.api.core.config.SpongeYmlConfigClass
import org.spongepowered.configurate.objectmapping.ConfigSerializable
import org.spongepowered.configurate.objectmapping.meta.Comment

/**
 * `discord-link/config.yml`. The gate is off unless switched on per server (formerly the whole
 * plugin was only installed on the survival servers).
 */
@ConfigSerializable
data class DiscordLinkConfig(
    @param:Comment("Players need a linked Discord account to join this server.")
    var enabled: Boolean = false,
    @param:Comment("Additionally, the linked Discord account must be a member of our Discord server.")
    var membershipRequired: Boolean = true,
) {
    companion object : SpongeYmlConfigClass<DiscordLinkConfig>(
        DiscordLinkConfig::class.java,
        PaperDiscordLinkFeature.dataPath,
        "config.yml"
    )
}
