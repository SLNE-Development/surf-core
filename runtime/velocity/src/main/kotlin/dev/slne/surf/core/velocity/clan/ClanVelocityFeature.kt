package dev.slne.surf.core.velocity.clan

import dev.slne.surf.core.core.client.clan.ClanClient
import dev.slne.surf.core.velocity.PlayerVelocityPlugin
import dev.slne.surf.core.velocity.VelocityPlayerFeature
import dev.slne.surf.core.velocity.clan.listener.JoinInviteListener
import dev.slne.surf.core.velocity.command.clanAdminActions
import dev.slne.surf.core.velocity.plugin

/**
 * The clan feature of [PlayerVelocityPlugin] (formerly the `surf-clan-velocity` plugin).
 */
object ClanVelocityFeature : VelocityPlayerFeature {
    override val id = "clan"

    override suspend fun onLoad() {
        ClanClient.load(dataDirectory)
    }

    override suspend fun onEnable() {
        plugin.eventManager.register(plugin, JoinInviteListener)
    }

    override fun adminActions() = clanAdminActions()
}
