package dev.slne.surf.core.paper.discordlink

import dev.slne.surf.core.api.join.JoinRequirements
import dev.slne.surf.core.paper.PaperFeature

/**
 * The former surf-whitelist (surf-freebuild-whitelist) Paper plugin, now the `discord-link` join
 * gate: players need a linked Discord account (and membership on our Discord server) to join.
 *
 * It no longer opens connections of its own: the link is looked up through the microservice
 * (`ConnectionRpcService`), the membership is asked from the surf-discord bot over the shared Redis
 * connection. The gate itself is off until enabled per server (`/surfcore discord-link enable`).
 */
object PaperDiscordLinkFeature : PaperFeature {
    override val name = "discord-link"
    override val switchable = true

    override suspend fun onLoad() {
        DiscordLinkConfig.getConfig()
    }

    override suspend fun onEnable() {
        JoinRequirements.register(DiscordLinkRequirement.ID, DiscordLinkRequirement)
    }

    override suspend fun onDisable() {
        JoinRequirements.unregister(DiscordLinkRequirement.ID)
    }

    override fun adminActions() = discordLinkAdminActions()
}
